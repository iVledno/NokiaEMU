package nokiaemu.util;

import java.io.IOException;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Asks the home router to let a port through to this PC (UPnP "port mapping"), so that a lobby hosted here
 * can be reached from the internet without setting the router up by hand. Only done when the user asks for
 * it. Routers with UPnP switched off simply do not answer.
 */
public final class RouterPort {
    /** The router's port-mapping service: where to send requests, and which kind it is. */
    public record Service(String controlUrl, String type) { }

    private static final String[] SEARCH = {"urn:schemas-upnp-org:device:InternetGatewayDevice:1", "urn:schemas-upnp-org:device:InternetGatewayDevice:2"};
    private static final Pattern LOCATION = Pattern.compile("(?im)^location:\\s*(\\S+)\\s*$");
    private static final Pattern SERVICE = Pattern.compile("(?s)<service>(.*?)</service>");

    private final Service service;
    private final String localAddress;

    private RouterPort(Service service, String localAddress) {
        this.service = service;
        this.localAddress = localAddress;
    }

    /** Finds the router on the local network. Throws with a message for the user when none answers. */
    public static RouterPort find() throws IOException {
        List<String> locations = new ArrayList<>();
        try (DatagramSocket s = new DatagramSocket()) {
            s.setSoTimeout(700);
            for (String st : SEARCH) {
                byte[] q = ("M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\nST: " + st + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII);
                s.send(new DatagramPacket(q, q.length, InetAddress.getByName("239.255.255.250"), 1900));
            }
            byte[] buf = new byte[2048];
            for (long until = System.currentTimeMillis() + 3000; System.currentTimeMillis() < until && locations.isEmpty();) {
                DatagramPacket p = new DatagramPacket(buf, buf.length);
                try {
                    s.receive(p);
                } catch (SocketTimeoutException e) {
                    continue;
                }
                Matcher m = LOCATION.matcher(new String(p.getData(), 0, p.getLength(), StandardCharsets.ISO_8859_1));
                if (m.find()) locations.add(m.group(1));
            }
        }
        for (String location : locations) {
            try {
                return at(location);
            } catch (IOException e) {
                // try the next answer
            }
        }
        throw new IOException("The router did not answer (UPnP may be switched off in it).");
    }

    /** The router whose description is at this address. */
    public static RouterPort at(String location) throws IOException {
        URL url = URI.create(location).toURL();
        Service s = service(http(url, null, null), location);
        if (s == null) throw new IOException("The router has no port-mapping service.");
        String local;
        try (Socket probe = new Socket()) {       // which of this PC's addresses the router sees
            probe.connect(new InetSocketAddress(url.getHost(), url.getPort() < 0 ? 80 : url.getPort()), 3000);
            local = probe.getLocalAddress().getHostAddress();
        }
        return new RouterPort(s, local);
    }

    /** The port-mapping service in a router's description, its address made complete; null when there is none. */
    public static Service service(String description, String location) {
        Matcher base = Pattern.compile("(?s)<URLBase>\\s*(.*?)\\s*</URLBase>").matcher(description);
        String root = base.find() && !base.group(1).isEmpty() ? base.group(1) : location;
        Matcher m = SERVICE.matcher(description);
        while (m.find()) {
            String type = tag(m.group(1), "serviceType"), control = tag(m.group(1), "controlURL");
            if (type == null || control == null) continue;
            if (!type.contains(":WANIPConnection:") && !type.contains(":WANPPPConnection:")) continue;
            return new Service(URI.create(root).resolve(control).toString(), type);
        }
        return null;
    }

    private static String tag(String xml, String name) {
        Matcher m = Pattern.compile("(?s)<(?:\\w+:)?" + name + "[^>]*>\\s*(.*?)\\s*</(?:\\w+:)?" + name + ">").matcher(xml);
        return m.find() ? m.group(1) : null;
    }

    /** The request that is sent for an action, with its values in order (name, value, name, value...). */
    public static String soap(String serviceType, String action, String... kv) {
        StringBuilder b = new StringBuilder("<?xml version=\"1.0\"?>\r\n<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" "
                + "s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\"><s:Body><u:" + action + " xmlns:u=\"" + serviceType + "\">");
        for (int i = 0; i + 1 < kv.length; i += 2) b.append('<').append(kv[i]).append('>').append(escape(kv[i + 1])).append("</").append(kv[i]).append('>');
        return b.append("</u:").append(action).append("></s:Body></s:Envelope>\r\n").toString();
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private String call(String action, String... kv) throws IOException {
        return http(URI.create(service.controlUrl()).toURL(), "\"" + service.type() + "#" + action + "\"", soap(service.type(), action, kv));
    }

    /** Lets the port (TCP) through to this PC. Throws with the router's reason when it refuses. */
    public void open(int port, String what) throws IOException {
        IOException first = null;
        for (String lease : new String[] {"0", "86400"}) {     // some routers take only lasting mappings, some only timed ones
            try {
                call("AddPortMapping", "NewRemoteHost", "", "NewExternalPort", String.valueOf(port), "NewProtocol", "TCP",
                        "NewInternalPort", String.valueOf(port), "NewInternalClient", localAddress, "NewEnabled", "1",
                        "NewPortMappingDescription", what, "NewLeaseDuration", lease);
                return;
            } catch (IOException e) {
                if (first == null) first = e;
            }
        }
        throw first;
    }

    /** Takes the mapping away again. */
    public void close(int port) throws IOException {
        call("DeletePortMapping", "NewRemoteHost", "", "NewExternalPort", String.valueOf(port), "NewProtocol", "TCP");
    }

    /** The address the internet sees this network under, as the router tells it; "" when it does not say. */
    public String publicAddress() {
        try {
            String a = tag(call("GetExternalIPAddress"), "NewExternalIPAddress");
            return a == null || !a.matches("[0-9.]{7,15}") || a.equals("0.0.0.0") ? "" : a;
        } catch (IOException e) {
            return "";
        }
    }

    public String localAddress() { return localAddress; }

    private static String http(URL url, String soapAction, String body) throws IOException {
        if (!"http".equals(url.getProtocol())) throw new IOException("not a router address");
        HttpURLConnection c = (HttpURLConnection) url.openConnection(java.net.Proxy.NO_PROXY);
        c.setConnectTimeout(3000);
        c.setReadTimeout(5000);
        if (body != null) {
            byte[] data = body.getBytes(StandardCharsets.UTF_8);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"");
            c.setRequestProperty("SOAPAction", soapAction);
            c.setFixedLengthStreamingMode(data.length);
            try (OutputStream out = c.getOutputStream()) {
                out.write(data);
            }
        }
        int code = c.getResponseCode();
        if (code != 200) {
            String err = c.getErrorStream() == null ? "" : new String(c.getErrorStream().readNBytes(8192), StandardCharsets.UTF_8);
            String why = tag(err, "errorDescription"), number = tag(err, "errorCode");
            throw new IOException("the router refused" + (why != null ? ": " + why : number != null ? " (error " + number + ")" : " (" + code + ")"));
        }
        return new String(c.getInputStream().readNBytes(1 << 18), StandardCharsets.UTF_8);
    }
}
