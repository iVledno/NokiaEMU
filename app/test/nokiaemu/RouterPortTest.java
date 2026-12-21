package nokiaemu;

import static nokiaemu.TestMain.check;
import static nokiaemu.TestMain.eq;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import com.sun.net.httpserver.HttpServer;

import nokiaemu.util.RouterPort;

final class RouterPortTest {
    private static final String TYPE = "urn:schemas-upnp-org:service:WANIPConnection:1";
    private static final String DESCRIPTION = "<?xml version=\"1.0\"?><root xmlns=\"urn:schemas-upnp-org:device-1-0\"><device>"
            + "<serviceList><service><serviceType>urn:schemas-upnp-org:service:Layer3Forwarding:1</serviceType><controlURL>/l3f</controlURL></service></serviceList>"
            + "<deviceList><device><deviceList><device><serviceList><service>\n <serviceType>" + TYPE + "</serviceType>\n"
            + " <controlURL>/ctl/IPConn</controlURL>\n</service></serviceList></device></deviceList></device></deviceList></device></root>";

    static void testTheRoutersDescriptionGivesItsPortService() {
        RouterPort.Service s = RouterPort.service(DESCRIPTION, "http://192.168.1.1:5000/rootDesc.xml");
        eq("http://192.168.1.1:5000/ctl/IPConn", s.controlUrl());
        eq(TYPE, s.type());
        eq("http://10.0.0.1:49152/upnp/control", RouterPort.service("<root><URLBase>http://10.0.0.1:49152/</URLBase><service>"
                + "<serviceType>urn:schemas-upnp-org:service:WANPPPConnection:1</serviceType><controlURL>upnp/control</controlURL></service></root>",
                "http://10.0.0.1:1900/desc").controlUrl());
        check(RouterPort.service("<root><service><serviceType>urn:x:service:Other:1</serviceType><controlURL>/c</controlURL></service></root>", "http://h/") == null,
                "no port service, no answer");
        check(RouterPort.soap(TYPE, "AddPortMapping", "NewPortMappingDescription", "a<b&c").contains("<NewPortMappingDescription>a&lt;b&amp;c</NewPortMappingDescription>"),
                "values are escaped");
    }

    /** A made-up router on this PC: takes the requests a real one gets and answers like one. */
    static void testOpeningAndClosingAPortTalksToTheRouter() throws IOException {
        List<String> asked = new ArrayList<>();
        HttpServer router = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        router.createContext("/rootDesc.xml", x -> {
            byte[] b = DESCRIPTION.getBytes(StandardCharsets.UTF_8);
            x.sendResponseHeaders(200, b.length);
            x.getResponseBody().write(b);
            x.close();
        });
        router.createContext("/ctl/IPConn", x -> {
            String body = new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String action = x.getRequestHeaders().getFirst("SOAPAction");
            asked.add(action + " " + body);
            boolean refuse = action.contains("AddPortMapping") && body.contains("<NewLeaseDuration>0<");
            String answer = refuse ? "<s:Envelope><s:Body><s:Fault><detail><UPnPError><errorCode>725</errorCode>"
                    + "<errorDescription>OnlyPermanentLeasesSupported</errorDescription></UPnPError></detail></s:Fault></s:Body></s:Envelope>"
                    : "<s:Envelope><s:Body><u:R><NewExternalIPAddress>203.0.113.7</NewExternalIPAddress></u:R></s:Body></s:Envelope>";
            byte[] b = answer.getBytes(StandardCharsets.UTF_8);
            x.sendResponseHeaders(refuse ? 500 : 200, b.length);
            x.getResponseBody().write(b);
            x.close();
        });
        router.start();
        try {
            RouterPort r = RouterPort.at("http://127.0.0.1:" + router.getAddress().getPort() + "/rootDesc.xml");
            eq("127.0.0.1", r.localAddress());
            r.open(6120, "Nokia Emulator lobby");
            eq(2, asked.size());                    // the lasting mapping was refused, the timed one taken
            check(asked.get(1).startsWith("\"" + TYPE + "#AddPortMapping\""), "the action is named: " + asked.get(1));
            for (String part : new String[] {"<NewExternalPort>6120<", "<NewInternalPort>6120<", "<NewProtocol>TCP<", "<NewInternalClient>127.0.0.1<",
                    "<NewLeaseDuration>86400<", "<NewPortMappingDescription>Nokia Emulator lobby<"}) {
                check(asked.get(1).contains(part), "asks for " + part);
            }
            eq("203.0.113.7", r.publicAddress());
            r.close(6120);
            check(asked.get(3).contains("#DeletePortMapping") && asked.get(3).contains("<NewExternalPort>6120<"), "the mapping is taken away");
        } finally {
            router.stop(0);
        }
    }
}
