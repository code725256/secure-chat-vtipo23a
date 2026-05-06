package com.example;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;

public class NetworkInfoUtil {

    private NetworkInfoUtil() {
    }

    public static List<IpInfo> getIpInfos() {
        List<IpInfo> result = new ArrayList<>();

        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();

            for (NetworkInterface networkInterface : Collections.list(interfaces)) {
                if (!networkInterface.isUp() || networkInterface.isLoopback()) {
                    continue;
                }

                Enumeration<InetAddress> addresses = networkInterface.getInetAddresses();

                for (InetAddress address : Collections.list(addresses)) {
                    if (address instanceof Inet4Address && !address.isLoopbackAddress()) {
                        String ip = address.getHostAddress();
                        result.add(new IpInfo(ip, classify(ip)));
                    }
                }
            }
        } catch (Exception e) {
            // Return an empty list below.
        }

        return result;
    }

    public static String getPreferredIp() {
        String lan = null;

        for (IpInfo info : getIpInfos()) {
            if ("Radmin VPN".equals(info.type)) {
                return info.ip;
            }

            if (lan == null && "LAN".equals(info.type)) {
                lan = info.ip;
            }
        }

        if (lan != null) {
            return lan;
        }

        List<IpInfo> infos = getIpInfos();
        return infos.isEmpty() ? "127.0.0.1" : infos.get(0).ip;
    }

    public static String getVpnIpText() {
        for (IpInfo info : getIpInfos()) {
            if ("Radmin VPN".equals(info.type)) {
                return info.ip;
            }
        }

        return "not found";
    }

    public static String getAllIpsText() {
        List<String> lines = new ArrayList<>();

        for (IpInfo info : getIpInfos()) {
            lines.add(info.ip + " (" + info.type + ")");
        }

        return lines.isEmpty() ? "not found" : String.join(System.lineSeparator(), lines);
    }

    private static String classify(String ip) {
        if (ip.startsWith("26.")) {
            return "Radmin VPN";
        }

        if (ip.startsWith("192.168.") || ip.startsWith("10.") || is172Lan(ip)) {
            return "LAN";
        }

        return "IPv4";
    }

    private static boolean is172Lan(String ip) {
        String[] parts = ip.split("\\.");

        if (parts.length < 2 || !"172".equals(parts[0])) {
            return false;
        }

        try {
            int second = Integer.parseInt(parts[1]);
            return second >= 16 && second <= 31;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    public static class IpInfo {
        public final String ip;
        public final String type;

        IpInfo(String ip, String type) {
            this.ip = ip;
            this.type = type;
        }
    }
}
