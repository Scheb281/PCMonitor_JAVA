package com.example;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

import java.sql.Statement;

public class DataBase {
    private String url = "jdbc:sqlserver://localhost:1433;" 
                   + "databaseName=MyDb;"
                   + "encrypt=true;"
                   + "trustServerCertificate=true;";
    private String user = "sa";
    private String password = "your_password";

    public DataBase() throws SQLException {
        try(
            Connection conn = DriverManager.getConnection(url, user, password);
            var stmt = conn.createStatement()
        )
        {
            String SystemSnapshots = """
                IF OBJECT_ID('SystemSnapshots', 'U') IS NULL
                CREATE TABLE SystemSnapshots (
                    id INT IDENTITY(1,1) PRIMARY KEY,
                    cpu FLOAT NOT NULL,
                    process_count BIGINT NOT NULL,
                    memory DECIMAL(5, 2) NOT NULL,
                    checked_at DATETIME2 DEFAULT SYSDATETIME()
                    );
                """;

            String disksTable = """
                IF OBJECT_ID('DisksMetrics', 'U') IS NULL
                CREATE TABLE DisksMetrics (
                    id INT IDENTITY(1,1) PRIMARY KEY,
                    snapshot_id INT NOT NULL FOREIGN KEY REFERENCES SystemSnapshots(id) ON DELETE CASCADE,
                    disk_name NVARCHAR(255) NOT NULL,
                    alert_status VARCHAR(50) NOT NULL,
                    total_gb FLOAT NOT NULL,
                    used_gb FLOAT NOT NULL,
                    free_gb FLOAT NOT NULL
                );
                """;
            stmt.addBatch(SystemSnapshots);
            stmt.addBatch(disksTable);
            stmt.executeBatch();
        }
    }
    public void saveFullSnapshot(double cpu, long processCount, double memory, List<ScanDisks.DiskStatus> disks) throws SQLException {
        String insertSnapshot = "INSERT INTO SystemSnapshots (cpu, process_count, memory) VALUES (?, ?, ?)";
        String insertDisk = "INSERT INTO DisksMetrics (snapshot_id, disk_name, alert_status, total_gb, used_gb, free_gb) VALUES (?, ?, ?, ?, ?, ?)";

        try (Connection conn = DriverManager.getConnection(url, user, password)) {
            conn.setAutoCommit(false);

            int snapshotId;
            try (PreparedStatement psSnap = conn.prepareStatement(insertSnapshot, Statement.RETURN_GENERATED_KEYS)) {
                psSnap.setDouble(1, cpu);
                psSnap.setLong(2, processCount);
                psSnap.setDouble(3, memory);
                psSnap.executeUpdate();

                try (ResultSet rs = psSnap.getGeneratedKeys()) {
                    rs.next();
                    snapshotId = rs.getInt(1);
                }
            }

            try (PreparedStatement psDisk = conn.prepareStatement(insertDisk)) {
                for (ScanDisks.DiskStatus disk : disks) {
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

            conn.commit();
        }
    }
    public ResultSet GetLastMetric() throws SQLException{
        String sql = """
            SELECT 
                s.id AS check_id,
                s.checked_at,
                s.cpu,
                s.process_count,
                s.memory,
                d.disk_name,
                d.alert_status,
                d.used_gb,
                d.free_gb
            FROM SystemSnapshots s
            LEFT JOIN DisksMetrics d ON s.id = d.snapshot_id
            ORDER BY s.checked_at ASC
            LIMIT 1;
        """;
        try(Connection conn = DriverManager.getConnection(url, user, password);
            PreparedStatement pstmt = conn.prepareStatement(sql)
        ){
            ResultSet rs = pstmt.executeQuery();
            return rs;
        }
    }
}
