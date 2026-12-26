package com.example;

import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class MetricsAssembly {
    private ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
    private GetStatsComp comp = new GetStatsComp();
    private final DataBase db;

    public MetricsAssembly() throws SQLException{
        this(new DataBase());
    }

    public MetricsAssembly(DataBase db) {
        this.db = db;
    }


    public void UpdateMetrics() {
        scheduler.scheduleWithFixedDelay(() -> {
            try {
                InsertMetricsInDataBase();
            } catch (SQLException | RuntimeException e) {
                e.printStackTrace();
            }
        }, 0, 1, TimeUnit.HOURS);
    }

    public void InsertMetricsInDataBase() throws SQLException{
        Metrics metrics = this.GetsMetrics();
        db.saveFullSnapshot(metrics);
    }

    private Metrics GetsMetrics(){
        double memory = comp.GetMemory();
        long process = comp.GetCountProcess();
        List<ScanDisks.DiskStatus> disks = comp.GetStatusDisks();
        // Prime the CPU counter before the existing one-second process sample.
        comp.GetLoadCPU();
        List<DataBase.ProcessMetric> processes = comp.GetProcessMetrics();
        double cpu = comp.GetLoadCPU();

        return new Metrics(cpu, memory, process, disks, processes);
    }
}