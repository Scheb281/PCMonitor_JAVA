package com.example;

import com.sun.management.OperatingSystemMXBean;
import java.lang.management.ManagementFactory;

import java.util.List;


public class GetStatsComp {
    private OperatingSystemMXBean osBean = ManagementFactory.getPlatformMXBean(OperatingSystemMXBean.class);
    public double GetMemory(){
        long totalRAM = osBean.getTotalMemorySize();
        long freeRAM = osBean.getFreeMemorySize();
        long usedRAM = totalRAM - freeRAM;
        double ramLoadPercent = (double) usedRAM / totalRAM * 100.0;
        return ramLoadPercent;
    }
    public long GetCountProcess(){
        long processCount = ProcessHandle.allProcesses().count();
        return processCount;
    }
    public List<ScanDisks.DiskStatus> GetStatusDisks(){
        return ScanDisks.checkAllDisks();
    }

    public double GetLoadCPU(){
        double systemCPU = this.osBean.getCpuLoad();
        return systemCPU;
    }
}
