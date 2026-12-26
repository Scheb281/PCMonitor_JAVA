package com.example;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class DataBase {
    private final String url;
    private final String user;
    private final String password;
    private final boolean windowsAuthentication;


    public record ProcessMetric(
        int pid,
        String name,
        double cpuUsage,
        double memoryUsage
    ) {}

    public DataBase() throws SQLException {
        String configuredUrl = System.getenv("PCMONITOR_DB_URL");
        boolean local = configuredUrl == null || configuredUrl.isBlank();

        url = local ? "jdbc:h2:file:./data/pcmonitor;MODE=MSSQLServer" : configuredUrl;
        user = local ? "sa" : System.getenv().getOrDefault("PCMONITOR_DB_USER", "sa");
        password = local ? "" : System.getenv("PCMONITOR_DB_PASSWORD");

        windowsAuthentication = url.toLowerCase(java.util.Locale.ROOT)
            .contains(";integratedsecurity=true;");
        if (!local && !windowsAuthentication && (password == null || password.isBlank())) {
            throw new SQLException("Set PCMONITOR_DB_PASSWORD before starting the server");
        }
        try(
            Connection conn = openConnection();
            var stmt = conn.createStatement()
        )
        {
            String SystemSnapshots = """
                CREATE TABLE %sSystemSnapshots (
                    id INT IDENTITY(1,1) PRIMARY KEY,
                    cpu FLOAT NOT NULL,
                    process_count BIGINT NOT NULL,
                    memory DECIMAL(5, 2) NOT NULL,
                    checked_at DATETIME2 DEFAULT CURRENT_TIMESTAMP
                );
                """;
            
            String ProcessMetrics = """
                CREATE TABLE %sProcessMetrics (
                    id INT IDENTITY(1,1) PRIMARY KEY,
                    pid INT NOT NULL,
                    snapshot_id INT NOT NULL REFERENCES SystemSnapshots(id) ON DELETE CASCADE,
                    process_name NVARCHAR(255) NOT NULL,
                    cpu_usage FLOAT NOT NULL,
                    memory_usage FLOAT NOT NULL
                );
                """;

            String disksTable = """
                CREATE TABLE %sDisksMetrics (
                    id INT IDENTITY(1,1) PRIMARY KEY,
                    snapshot_id INT NOT NULL REFERENCES SystemSnapshots(id) ON DELETE CASCADE,
                    disk_name NVARCHAR(255) NOT NULL,
                    alert_status VARCHAR(50) NOT NULL,
                    total_gb FLOAT NOT NULL,
                    used_gb FLOAT NOT NULL,
                    free_gb FLOAT NOT NULL
                );
                """;
            String tablePrefix = local ? "IF NOT EXISTS " : "";
            stmt.addBatch(local ? SystemSnapshots.formatted(tablePrefix) : "IF OBJECT_ID('SystemSnapshots', 'U') IS NULL " + SystemSnapshots.formatted(""));
            stmt.addBatch(local ? ProcessMetrics.formatted(tablePrefix) : "IF OBJECT_ID('ProcessMetrics', 'U') IS NULL " + ProcessMetrics.formatted(""));
            stmt.addBatch(local ? disksTable.formatted(tablePrefix) : "IF OBJECT_ID('DisksMetrics', 'U') IS NULL " + disksTable.formatted(""));
            stmt.executeBatch();

            if (!local) {
                stmt.executeUpdate("""
                    IF COL_LENGTH('ProcessMetrics', 'pid') IS NULL
                        ALTER TABLE ProcessMetrics ADD pid INT NULL;
                    """);
            }
        }
    }
    private Connection openConnection() throws SQLException {
        if (windowsAuthentication) {
            return DriverManager.getConnection(url);
        }
        return DriverManager.getConnection(url, user, password);
    }

    public void saveFullSnapshot(Metrics metrics) throws SQLException {
        String insertSnapshot = "INSERT INTO SystemSnapshots (cpu, process_count, memory) VALUES (?, ?, ?)";
        String insertDisk = "INSERT INTO DisksMetrics (snapshot_id, disk_name, alert_status, total_gb, used_gb, free_gb) VALUES (?, ?, ?, ?, ?, ?)";
        String insertProcess = "INSERT INTO ProcessMetrics (snapshot_id, pid, process_name, cpu_usage, memory_usage) VALUES (?, ?, ?, ?, ?)";

        try (Connection conn = openConnection()) {
            conn.setAutoCommit(false);

            int snapshotId;
            try (PreparedStatement psSnap = conn.prepareStatement(insertSnapshot, Statement.RETURN_GENERATED_KEYS)) {
                psSnap.setDouble(1, metrics.cpu());
                psSnap.setLong(2, metrics.process());
                psSnap.setDouble(3, metrics.memory());
                psSnap.executeUpdate();

                try (ResultSet rs = psSnap.getGeneratedKeys()) {
                    rs.next();
                    snapshotId = rs.getInt(1);
                }
            }

            try (PreparedStatement psDisk = conn.prepareStatement(insertDisk)) {
                for (ScanDisks.DiskStatus disk : metrics.disks()) {
                    psDisk.setInt(1, snapshotId);
                    psDisk.setString(2, disk.device());
                    psDisk.setString(3, disk.alert().name());
                    psDisk.setDouble(4, disk.totalGb());
                    psDisk.setDouble(5, disk.usedGb());
                    psDisk.setDouble(6, disk.freeGb());
                    psDisk.addBatch();
                }
                psDisk.executeBatch();
            }

            try (PreparedStatement psProcess = conn.prepareStatement(insertProcess)) {
                for (DataBase.ProcessMetric process : metrics.processes()) {
                    psProcess.setInt(1, snapshotId);
                    psProcess.setInt(2, process.pid());
                    psProcess.setString(3, process.name());
                    psProcess.setDouble(4, process.cpuUsage());
                    psProcess.setDouble(5, process.memoryUsage());
                    psProcess.addBatch();
                }
                psProcess.executeBatch();
            }

            conn.commit();
        }
    }
    public List<Metrics> GetFromDateMetrics(LocalDateTime pastDate, LocalDateTime currentDate) throws SQLException {
        return readMetrics(pastDate, currentDate, null);
    }

    public List<Metrics> GetLastMetrics() throws SQLException {
        try (Connection conn = openConnection();
             Statement statement = conn.createStatement();
             ResultSet rs = statement.executeQuery(
                 "SELECT TOP (1) id FROM SystemSnapshots ORDER BY id DESC")) {
            if (rs.next()) {
                return readMetrics(null, null, rs.getInt("id"));
            }
            return List.of();
        }
    }

    private List<Metrics> readMetrics(
            LocalDateTime pastDate, LocalDateTime currentDate, Integer snapshotId
    ) throws SQLException {
        String filter = snapshotId == null ? "s.checked_at BETWEEN ? AND ?" : "s.id = ?";
        String snapshotsSql = """
            SELECT 
                id,
                checked_at,
                cpu,
                memory,
                process_count
            FROM SystemSnapshots AS s
            WHERE %s
            ORDER BY checked_at, id
            """.formatted(filter);

        String disksSql = """
            SELECT 
                d.snapshot_id,
                d.disk_name,
                d.alert_status,
                d.total_gb,
                d.used_gb,
                d.free_gb
            FROM DisksMetrics AS d
            JOIN SystemSnapshots AS s ON s.id = d.snapshot_id
            WHERE %s
            ORDER BY d.snapshot_id, d.id
            """.formatted(filter);

        String processesSql = """
            SELECT p.snapshot_id, p.process_name, p.cpu_usage, p.memory_usage, p.pid
            FROM ProcessMetrics AS p
            JOIN SystemSnapshots AS s ON s.id = p.snapshot_id
            WHERE %s
            ORDER BY p.snapshot_id, p.cpu_usage DESC, p.id
            """.formatted(filter);

        Map<Integer, List<ScanDisks.DiskStatus>> disksBySnapshot = new HashMap<>();
        Map<Integer, List<ProcessMetric>> processesBySnapshot = new HashMap<>();
        List<Metrics> result = new ArrayList<>();


        try (Connection conn = openConnection();
            PreparedStatement disks = conn.prepareStatement(disksSql);
            PreparedStatement processes = conn.prepareStatement(processesSql);
            PreparedStatement snapshots = conn.prepareStatement(snapshotsSql)) {

            for (PreparedStatement statement : List.of(disks, processes, snapshots)) {
                if (snapshotId == null) {
                    statement.setObject(1, pastDate);
                    statement.setObject(2, currentDate);
                } else {
                    statement.setInt(1, snapshotId);
                }
            }

            try (ResultSet rs = disks.executeQuery()) {
                while (rs.next()) {
                    var disk = new ScanDisks.DiskStatus(
                        rs.getString("disk_name"),
                        ScanDisks.DiskAlert.valueOf(rs.getString("alert_status")),
                        rs.getDouble("total_gb"),
                        rs.getDouble("used_gb"),
                        rs.getDouble("free_gb")
                    );

                    disksBySnapshot.computeIfAbsent(rs.getInt("snapshot_id"), id -> new ArrayList<>()).add(disk);
                }
            }

            try (ResultSet rs = processes.executeQuery()) {
                while (rs.next()) {
                    var process = new ProcessMetric(
                        rs.getObject("pid") == null ? -1 : rs.getInt("pid"),
                        rs.getString("process_name"),
                        rs.getDouble("cpu_usage"),
                        rs.getDouble("memory_usage")
                    );

                    processesBySnapshot.computeIfAbsent(rs.getInt("snapshot_id"), id -> new ArrayList<>()).add(process);
                }
            }

            try (ResultSet rs = snapshots.executeQuery()) {
                while (rs.next()) {
                    int id = rs.getInt("id");

                    result.add(new Metrics(
                        rs.getDouble("cpu"),
                        rs.getDouble("memory"),
                        rs.getLong("process_count"),
                        disksBySnapshot.getOrDefault(id, List.of()),
                        processesBySnapshot.getOrDefault(id, List.of()),
                        rs.getObject("checked_at", LocalDateTime.class)
                    ));
                }
                }
            }

            return result;
        }
}
