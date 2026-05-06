package com.example;
// NetworkUtil.java
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;

public class NetworkUtil {

    public static String getMyIP() {
        List<String> addresses = getAllIPs();

        for (String address : addresses) {
            if (address.startsWith("26.")) {
                return address;
            }
        }

        for (String address : addresses) {
            if (address.startsWith("192.168.")
                    || address.startsWith("10.")
                    || address.startsWith("172.")) {
                return address;
            }
        }

        return addresses.isEmpty() ? "localhost" : addresses.get(0);
    }

    public static boolean isRadminActive() {
        return getRadminIP() != null;
    }

    public static String getRadminIP() {
        for (String address : getAllIPs()) {
            if (address.startsWith("26.")) {
                return address;
            }
        }

        return null;
    }

    public static String getRadminStatusText() {
        String radminIp = getRadminIP();

        if (radminIp == null) {
            return "Radmin VPN: OFF";
        }

        return "Radmin VPN: ON (" + radminIp + ")";
    }

    public static List<String> getAllIPs() {
        List<String> result = new ArrayList<>();

        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();

            for (NetworkInterface networkInterface : Collections.list(interfaces)) {
                if (!networkInterface.isUp() || networkInterface.isLoopback()) {
                    continue;
                }

                Enumeration<InetAddress> addresses = networkInterface.getInetAddresses();

                for (InetAddress address : Collections.list(addresses)) {
                    if (address instanceof Inet4Address && !address.isLoopbackAddress()) {
                        result.add(address.getHostAddress());
                    }
                }
            }

        } catch (Exception e) {
            // Return localhost below if no network interface can be read.
        }

        return result;
    }

    public static String getAllIPsText() {
        List<String> addresses = getAllIPs();

        if (addresses.isEmpty()) {
            return "localhost";
        }

        return String.join("\n", addresses);
    }
}
