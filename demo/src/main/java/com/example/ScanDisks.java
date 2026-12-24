package com.example;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.File;
import java.nio.file.FileStore;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

public class ScanDisks {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    public enum DiskAlert {
        OK,
        DISK_UNREACHABLE,
        DISK_READ_ONLY,
        DISK_SMART_FAILED
    }
    public record DiskStatus(
        String device, 
        ScanDisks.DiskAlert alert,
        double totalGb,
        double usedGb,
        double freeGb
    ) {}

    public static List<DiskStatus> checkAllDisks() {
        List<DiskStatus> results = new ArrayList<>();
        String smartctlBin = resolveSmartctlPath();


        try {
            JsonNode scanRoot = runSmartctl(smartctlBin, "--scan", "-j");
            JsonNode devices = scanRoot.path("devices");

            if (!devices.isArray() || devices.isEmpty()) {
                results.add(new DiskStatus("unknown", DiskAlert.DISK_UNREACHABLE, 0, 0, 0));
                return results;
            }

            
            for (JsonNode devNode : devices) {
                String name = devNode.path("name").asText();
                String type = devNode.path("type").asText("");

                DiskAlert alert = checkSingleDisk(smartctlBin, name, type);
                results.add(new DiskStatus(name, alert, 0, 0, 0));
            }
        } catch (Exception e) {
            results.add(new DiskStatus("system", DiskAlert.DISK_UNREACHABLE, 0, 0, 0));
        }

        try {
            for (FileStore store : FileSystems.getDefault().getFileStores()) {
                long totalBytes = store.getTotalSpace();
                if (totalBytes > 0) {
                    long freeBytes = store.getUsableSpace();
                    double totalGb = Math.round((totalBytes / (1024.0 * 1024 * 1024)) * 100.0) / 100.0;
                    double freeGb = Math.round((freeBytes / (1024.0 * 1024 * 1024)) * 100.0) / 100.0;
                    double usedGb = Math.round((totalGb - freeGb) * 100.0) / 100.0;

                    DiskAlert mountAlert = store.isReadOnly() ? DiskAlert.DISK_READ_ONLY : DiskAlert.OK;
                    results.add(new DiskStatus(store.toString(), mountAlert, totalGb, usedGb, freeGb));
                }
            }
        } catch (Exception e) {
            results.add(new DiskStatus("filesystem", DiskAlert.DISK_UNREACHABLE, 0, 0, 0));
        }
            return results;
    }

    private static DiskAlert checkSingleDisk(String smartctlBin, String deviceName, String type) {
        try {
            List<String> cmd = new ArrayList<>(List.of(smartctlBin, "-H", "-j"));
            if (!type.isEmpty()) {
                cmd.add("-d");
                cmd.add(type);
            }
            cmd.add(deviceName);

            JsonNode info = runSmartctl(cmd.toArray(new String[0]));

            
            int exitStatus = info.path("smartctl").path("exit_status").asInt(0);
            if ((exitStatus & 1) != 0 || (exitStatus & 2) != 0) {
                return DiskAlert.DISK_UNREACHABLE;
            }

            boolean passed = info.path("smart_status").path("passed").asBoolean(true);
            return passed ? DiskAlert.OK : DiskAlert.DISK_SMART_FAILED;

        } catch (Exception e) {
            return DiskAlert.DISK_UNREACHABLE;
        }
    }

    public static DiskAlert checkMountPoint(Path mountPoint) {
        try {
            if (!Files.exists(mountPoint)) {
                return DiskAlert.DISK_UNREACHABLE;
            }
            FileStore store = Files.getFileStore(mountPoint);
            if (store.isReadOnly()) {
                return DiskAlert.DISK_READ_ONLY;
            }
            return DiskAlert.OK;
        } catch (Exception e) {
            return DiskAlert.DISK_UNREACHABLE;
        }
    }

    private static JsonNode runSmartctl(String... command) throws Exception {
        Process process = new ProcessBuilder(command)
                .redirectErrorStream(true)
                .start();

        if (!process.waitFor(5, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            throw new RuntimeException("Таймаут опроса диска");
        }
        return MAPPER.readTree(process.getInputStream());
    }

    private static String resolveSmartctlPath() {
        String os = System.getProperty("os.name").toLowerCase();
        
        if (os.contains("win")) {
            File winPath = new File("C:\\Program Files\\smartmontools\\bin\\smartctl.exe");
            return winPath.exists() ? winPath.getAbsolutePath() : "smartctl.exe";
        }

        File unixPath = new File("/usr/sbin/smartctl");
        return unixPath.exists() ? unixPath.getAbsolutePath() : "smartctl";
    }
}
