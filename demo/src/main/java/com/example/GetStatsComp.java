package com.example;

import com.example.DataBase.ProcessMetric;
import com.sun.management.OperatingSystemMXBean;
import java.lang.management.ManagementFactory;
import oshi.SystemInfo;
import oshi.software.os.OSProcess;
import oshi.software.os.OperatingSystem;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;


public class GetStatsComp {
    private OperatingSystemMXBean osBean = ManagementFactory.getPlatformMXBean(OperatingSystemMXBean.class);
    private SystemInfo si = new SystemInfo();
    private OperatingSystem os = si.getOperatingSystem();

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
    
    public List<DataBase.ProcessMetric> GetProcessMetrics() {
        List<DataBase.ProcessMetric> rMetrics = new ArrayList<>();
        long totalRAM = osBean.getTotalMemorySize();

        Map<Integer, OSProcess> prevProcesses = new HashMap<>();
        
        for (OSProcess p : os.getProcesses()) {
            prevProcesses.put(p.getProcessID(), p);
        }
        try {
            Thread.sleep(1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        List<OSProcess> processes = os.getProcesses(null, OperatingSystem.ProcessSorting.RSS_DESC, 0);
        
        
        int cpuCount = si.getHardware().getProcessor().getLogicalProcessorCount();


        for (OSProcess process : processes){
            int pid = process.getProcessID();
            String name = process.getName();
            double procentRAM = (double) process.getResidentMemory() / totalRAM * 100.0;
            OSProcess prev = prevProcesses.get(pid);
            double cpuLoad = 0.0;
            if (prev != null){
                cpuLoad = process.getProcessCpuLoadBetweenTicks(prev) / cpuCount * 100.0;
            }
            rMetrics.add(new ProcessMetric(pid, name, cpuLoad, procentRAM));
        }
        return rMetrics;
    }

    public double GetLoadCPU() {
        double load = osBean.getCpuLoad();
        return load < 0 ? load : load * 100.0;
    }
}
