package com.example;

import java.util.List;
import java.time.LocalDateTime;

public record Metrics(
    double cpu,
    double memory,
    long process,
    List<ScanDisks.DiskStatus> disks,
    List<DataBase.ProcessMetric> processes,
    LocalDateTime Time
) {
    public Metrics(
        double cpu,
        double memory,
        long process,
        List<ScanDisks.DiskStatus> disks,
        List<DataBase.ProcessMetric> processes
    ) {
        this(cpu, memory, process, disks, processes, LocalDateTime.now());
    }
}
