import com.sun.management.OperatingSystemMXBean;
import java.lang.management.ManagementFactory;

public class GetStatsComp {
    private OperatingSystemMXBean osBean = ManagementFactory.getPlatformMXBean(OperatingSystemMXBean.class);
    public double GetMemory(){
        long totalRAM = osBean.getTotalMemorySize();
        long freeRAM = osBean.getFreeMemorySize();
        long usedRam = totalRAM - freeRAM;
        double ramLoadPercent = (double) usedRAM / totalRAM * 100.0;
        return ramLoadPercent;
        
    }
    public double GetLoadCPU(){
        double systemCPU = this.osBean.getCpuLoad();
        return systemCPU;
    }
}
