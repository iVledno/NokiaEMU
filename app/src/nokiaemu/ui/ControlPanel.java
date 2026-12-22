package nokiaemu.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JSlider;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.Timer;

import nokiaemu.profile.PhoneProfile;
import nokiaemu.util.CallText;
import nokiaemu.util.GpsPosition;
import nokiaemu.util.Settings;
import nokiaemu.util.SmsPdu;
import nokiaemu.util.WlanNetworks;

/**
 * The phone's surroundings: battery and charger, SIM card, calls, incoming text messages, sound, clock
 * and slide. Live controls act at once; the ones the phone only reads when it starts say so and
 * are applied with "Restart phone".
 */
final class ControlPanel extends JDialog {
    private final PhoneFrame phone;
    private final Settings settings;
    private final JLabel status = Theme.muted(" ");
    private final JLabel restartNote = new JLabel(" ");
    private final JButton restart = Theme.button("Restart phone to apply", true);
    private Timer statusTimer;

    ControlPanel(PhoneFrame phone, PhoneProfile profile, Settings settings) {
        super(phone, profile.name + " controls", false);
        this.phone = phone;
        this.settings = settings;

        JPanel root = new JPanel();
        root.setLayout(new BoxLayout(root, BoxLayout.Y_AXIS));
        root.setBorder(Theme.pad(16, 16, 12, 16));
        Theme.opaqueBackground(root);

        JLabel title = new JLabel("Controls");
        title.setFont(Theme.TITLE);
        title.setForeground(Theme.TEXT);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        root.add(title);
        JLabel sub = Theme.muted("What is around the phone. Parts marked * need the phone to restart.");
        sub.setAlignmentX(Component.LEFT_ALIGNMENT);
        root.add(sub);
        root.add(Box.createVerticalStrut(12));

        root.add(section(battery()));
        root.add(Box.createVerticalStrut(10));
        root.add(section(sim()));
        root.add(Box.createVerticalStrut(10));
        root.add(section(calls()));
        root.add(Box.createVerticalStrut(10));
        if (profile.names("proximity")) {
            root.add(section(proximity()));
            root.add(Box.createVerticalStrut(10));
        }
        if (profile.has("sms")) {
            root.add(section(message()));
            root.add(Box.createVerticalStrut(10));
        }
        if (profile.has("camera")) {
            root.add(section(camera()));
            root.add(Box.createVerticalStrut(10));
        }
        if (profile.has("gps")) {
            root.add(section(gps()));
            root.add(Box.createVerticalStrut(10));
        }
        if (profile.has("wlan")) {
            root.add(section(wlan()));
            root.add(Box.createVerticalStrut(10));
        }
        root.add(section(apps()));
        root.add(Box.createVerticalStrut(10));
        root.add(section(soundAndClock(profile)));
        root.add(Box.createVerticalStrut(10));
        root.add(section(slide(profile)));
        root.add(Box.createVerticalStrut(10));
        root.add(section(notYet(profile)));
        root.add(Box.createVerticalStrut(12));

        JPanel foot = new JPanel(new BorderLayout(10, 0));
        foot.setOpaque(false);
        foot.setAlignmentX(Component.LEFT_ALIGNMENT);
        restartNote.setFont(Theme.SMALL);
        restartNote.setForeground(Theme.WARN);
        JPanel notes = new JPanel();
        notes.setOpaque(false);
        notes.setLayout(new BoxLayout(notes, BoxLayout.Y_AXIS));
        notes.add(restartNote);
        status.putClientProperty("html.disable", Boolean.TRUE);      // names of other people's phones appear in it
        notes.add(status);
        foot.add(notes, BorderLayout.CENTER);
        restart.setEnabled(false);
        restart.addActionListener(e -> {
            restart.setEnabled(false);
            restartNote.setText(" ");
            phone.restartPhone();
        });
        foot.add(restart, BorderLayout.EAST);
        root.add(foot);

        JScrollPane scroll = new JScrollPane(root, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(null);
        Theme.style(scroll);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        scroll.getViewport().setBackground(Theme.BG);
        setContentPane(scroll);
        pack();
        int maxH = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds().height - 40;
        setSize(Math.max(getWidth(), 440) + 18, Math.min(getHeight(), maxH));
    }

    private static JPanel section(JPanel content) {
        JPanel card = Theme.card();
        card.setLayout(new BorderLayout());
        card.add(content, BorderLayout.CENTER);
        card.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, card.getPreferredSize().height));
        return card;
    }

    private static JPanel column() {
        JPanel p = new JPanel(new GridBagLayout());
        p.setOpaque(false);
        return p;
    }

    private static GridBagConstraints at(int x, int y) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = x;
        c.gridy = y;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(3, 0, 3, 8);
        return c;
    }

    private static GridBagConstraints wide(int y) {
        GridBagConstraints c = at(0, y);
        c.gridwidth = 3;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        return c;
    }

    // ------------------------------------------------------------------ sections

    private JPanel battery() {
        JPanel p = column();
        p.add(Theme.heading("Battery"), wide(0));
        int level = settings.getInt("battery", 80);
        JSlider slider = new JSlider(0, 100, level);
        slider.setOpaque(false);
        slider.setFocusable(false);
        JLabel pct = Theme.label(level + " %");
        pct.setPreferredSize(new Dimension(48, 20));
        JCheckBox charger = Theme.check("Charger connected");
        charger.setSelected(settings.getBool("charger", false));
        Runnable apply = () -> {
            pct.setText(slider.getValue() + " %");
            if (slider.getValueIsAdjusting()) return;
            settings.set("battery", slider.getValue());
            settings.set("charger", charger.isSelected());
            report(phone.setBattery(slider.getValue(), charger.isSelected()), "Battery " + slider.getValue() + " %"
                    + (charger.isSelected() ? ", charging" : "") + " – the phone updates within a few seconds");
        };
        slider.addChangeListener(e -> apply.run());
        charger.addActionListener(e -> apply.run());
        GridBagConstraints c = at(0, 1);
        c.gridwidth = 2;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        p.add(slider, c);
        p.add(pct, at(2, 1));
        p.add(charger, wide(2));
        return p;
    }

    private JPanel sim() {
        JPanel p = column();
        p.add(Theme.heading("SIM card  *"), wide(0));
        JCheckBox in = Theme.check("SIM card inserted");
        in.setSelected(settings.getBool("sim", true));
        JTextField operator = Theme.field(settings.get("operator", "Nokia"), 14);
        JLabel note = Theme.muted("<html>Without a SIM the phone starts in Offline mode. The card sits under the<br>battery, so changing it means the phone goes off and starts again.</html>");
        Runnable changed = () -> {
            String name = operator.getText().replaceAll("[^A-Za-z0-9 ]", "").strip();
            settings.set("sim", in.isSelected());
            settings.set("operator", name.isEmpty() ? "Nokia" : name.substring(0, Math.min(16, name.length())));
            operator.setEnabled(in.isSelected());
            needsRestart();
        };
        in.addActionListener(e -> {
            changed.run();
            // As on the real phone: battery out, card out or in, battery back, switch on.
            String what = in.isSelected() ? "Put the SIM card in" : "Take the SIM card out";
            String[] choices = {"Do it now", "At the next start"};
            int a = JOptionPane.showOptionDialog(this, "<html>" + what + "?<br><br>On this phone the card sits under the battery, so the phone has to be off for it.<br>"
                    + "\"Do it now\" takes the battery out, changes the card and starts the phone again<br>(about a minute; whatever the phone had not saved is lost).</html>",
                    what, JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, choices, choices[0]);
            if (a == 0) {
                restart.setEnabled(false);
                restartNote.setText(" ");
                phone.restartPhone();
                say(in.isSelected() ? "SIM card in: the phone is starting again." : "SIM card out: the phone is starting again.", Theme.OK);
            }
        });
        operator.addActionListener(e -> changed.run());
        operator.addFocusListener(new java.awt.event.FocusAdapter() {
            @Override
            public void focusLost(java.awt.event.FocusEvent e) {
                if (!operator.getText().equals(settings.get("operator", "Nokia"))) changed.run();
            }
        });
        operator.setEnabled(in.isSelected());
        p.add(in, wide(1));
        p.add(Theme.label("Network name"), at(0, 2));
        GridBagConstraints c = at(1, 2);
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        p.add(operator, c);
        p.add(note, wide(3));

        // the phone's own number: what the other open phones dial and see (nokiaemu.util.PhoneExchange)
        JTextField number = Theme.field(phone.number(), 14);
        JLabel others = Theme.muted(" ");
        Runnable numberChanged = () -> {
            String n = CallText.tidyNumber(number.getText());
            if (n.equals(CallText.tidyNumber(phone.number()))) return;
            if (!CallText.validNumber(n) || n.length() < 3) {
                say("A phone number has 3 to 22 digits, with + in front for a country code.", Theme.WARN);
                number.setText(phone.number());
                return;
            }
            settings.set("myNumber", n);
            say("This phone's number is now " + n + ".", Theme.OK);
        };
        number.addActionListener(e -> numberChanged.run());
        number.addFocusListener(new java.awt.event.FocusAdapter() {
            @Override
            public void focusLost(java.awt.event.FocusEvent e) { numberChanged.run(); }
        });
        Runnable showOthers = () -> {
            StringBuilder b = new StringBuilder();
            for (PhoneFrame f : PhoneLink.others(phone)) {
                b.append(b.length() == 0 ? "" : "<br>").append(f.phoneName()).append(": ").append(f.number());
            }
            others.setText(b.length() == 0
                    ? "<html>Open another phone (right-click the phone – Open another phone...) and the two can<br>call and text each other by these numbers.</html>"
                    : "<html>Open now – dial or text these numbers from this phone:<br>" + b + "</html>");
        };
        showOthers.run();
        Timer othersPoll = new Timer(2000, e -> showOthers.run());
        addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override
            public void componentShown(java.awt.event.ComponentEvent e) { othersPoll.start(); }

            @Override
            public void componentHidden(java.awt.event.ComponentEvent e) { othersPoll.stop(); }
        });
        p.add(Theme.label("This phone's number"), at(0, 4));
        GridBagConstraints c2 = at(1, 4);
        c2.weightx = 1;
        c2.fill = GridBagConstraints.HORIZONTAL;
        p.add(number, c2);
        p.add(others, wide(5));
        return p;
    }

    private JPanel proximity() {
        JPanel p = column();
        p.add(Theme.heading("Proximity sensor"), wide(0));
        JCheckBox covered = Theme.check("Something covers the sensor (the phone is at your ear)");
        covered.addActionListener(e -> report(phone.setProximity(covered.isSelected()), covered.isSelected()
                ? "Sensor covered – in a call the phone turns its screen off and ignores touches"
                : "Sensor clear – the screen comes back"));
        p.add(covered, wide(1));
        p.add(Theme.muted("<html>The phone only looks at this sensor during a call or while an alarm rings.</html>"), wide(2));
        return p;
    }

    private JPanel calls() {
        JPanel p = column();
        p.add(Theme.heading("Calls"), wide(0));
        JTextField from = Theme.field(settings.get("callFrom", "+40722123456"), 14);
        JButton ring = Theme.button("Call the phone", false);
        JButton answer = Theme.button("Answer", false);
        JButton hangUp = Theme.button("Hang up", false);
        JLabel state = Theme.muted("No call.");
        answer.setToolTipText("The other side picks up the call the phone is making");
        hangUp.setToolTipText("The other side ends or rejects the call");
        answer.setEnabled(false);
        hangUp.setEnabled(false);

        ring.addActionListener(e -> {
            String number = CallText.tidyNumber(from.getText());
            if (!CallText.validNumber(number)) {
                say("The caller's number can have up to 22 digits, with + in front for a country code.", Theme.WARN);
                return;
            }
            if (!settings.getBool("sim", true)) {
                say("The phone has no SIM card, so nobody can call it.", Theme.WARN);
                return;
            }
            settings.set("callFrom", number);
            phone.callCommand("incoming " + number, error -> report(error, "The phone is ringing"));
        });
        answer.addActionListener(e -> phone.callCommand("answer", error -> report(error, "The other side answered")));
        hangUp.addActionListener(e -> phone.callCommand("hangup", error -> report(error, "The other side hung up")));

        // what the network sees, asked once a second while this window is open
        Timer poll = new Timer(1000, e -> phone.callState(s -> {
            state.setText(CallText.describe(s));
            answer.setEnabled(s.startsWith("dialing") || s.startsWith("alerting"));
            hangUp.setEnabled(!s.equals("idle") && !s.startsWith("ending"));
            ring.setEnabled(s.equals("idle"));
        }));
        addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override
            public void componentShown(java.awt.event.ComponentEvent e) { poll.start(); }

            @Override
            public void componentHidden(java.awt.event.ComponentEvent e) { poll.stop(); }
        });

        p.add(Theme.label("Caller"), at(0, 1));
        GridBagConstraints c = at(1, 1);
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        p.add(from, c);
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        row.setOpaque(false);
        row.add(ring);
        row.add(Box.createHorizontalStrut(8));
        row.add(answer);
        row.add(Box.createHorizontalStrut(8));
        row.add(hangUp);
        p.add(row, wide(2));
        p.add(state, wide(3));
        p.add(Theme.muted("<html>Dial on the phone to call out: the other side answers by itself after a few<br>"
                + "seconds. Dial another open phone's number and that phone rings instead.</html>"), wide(4));

        // the call's sound: played by this PC in place of the network (nokiaemu.audio.CallAudio)
        JCheckBox voice = Theme.check("Sound in calls: the other side's voice");
        voice.setSelected(settings.getBool("callVoice", true));
        JTextField says = Theme.field(settings.get("callSays", PhoneFrame.DEFAULT_GREETING), 14);
        JButton sayIt = Theme.button("Say it", false);
        JCheckBox mic = Theme.check("Record my microphone during a call");
        mic.setSelected(settings.getBool("callMic", false));
        Runnable saysChanged = () -> {
            String text = says.getText().strip();
            if (text.length() > nokiaemu.audio.Speech.MAX_TEXT) text = text.substring(0, nokiaemu.audio.Speech.MAX_TEXT);
            settings.set("callSays", text);
            phone.callAudio().setGreeting(text);
        };
        voice.addActionListener(e -> {
            settings.set("callVoice", voice.isSelected());
            phone.callAudio().setEnabled(voice.isSelected());
            says.setEnabled(voice.isSelected());
        });
        mic.addActionListener(e -> {
            settings.set("callMic", mic.isSelected());
            phone.callAudio().setMicrophone(mic.isSelected());
        });
        says.addFocusListener(new java.awt.event.FocusAdapter() {
            @Override
            public void focusLost(java.awt.event.FocusEvent e) { saysChanged.run(); }
        });
        java.awt.event.ActionListener speak = e -> {
            saysChanged.run();
            if (!phone.callAudio().inCall()) say(voice.isSelected() ? "The other side can only speak while a call is connected." : "Sound in calls is switched off.", Theme.WARN);
            else phone.callAudio().say(says.getText());
        };
        says.addActionListener(speak);
        sayIt.addActionListener(speak);
        says.setEnabled(voice.isSelected());
        p.add(voice, wide(5));
        p.add(Theme.label("The other side says"), at(0, 6));
        GridBagConstraints sc = at(1, 6);
        sc.weightx = 1;
        sc.fill = GridBagConstraints.HORIZONTAL;
        p.add(says, sc);
        p.add(sayIt, wide(7));
        p.add(mic, wide(8));
        p.add(Theme.muted("<html>The sentence is spoken (by Windows' own voice) when a call connects, and again<br>"
                + "with \"Say it\". Recordings of your microphone go to phone-files\\calls. The phone's<br>"
                + "own volume, loudspeaker and mute keys do not change this sound.</html>"), wide(9));
        return p;
    }

    private JPanel message() {
        JPanel p = column();
        p.add(Theme.heading("Incoming text message"), wide(0));
        JTextField from = Theme.field(settings.get("smsFrom", "+40722123456"), 14);
        JTextArea text = new JTextArea(settings.get("smsText", "Hello from the PC"), 3, 20);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        Theme.style(text);
        JButton send = Theme.button("Send to phone", false);
        send.addActionListener(e -> {
            String pdu;
            try {
                pdu = SmsPdu.deliver(from.getText(), text.getText());
            } catch (IllegalArgumentException ex) {
                say(capital(ex.getMessage()) + ".", Theme.WARN);
                return;
            }
            if (!settings.getBool("sim", true)) {
                say("The phone has no SIM card, so it cannot receive messages.", Theme.WARN);
                return;
            }
            settings.set("smsFrom", from.getText().strip());
            settings.set("smsText", text.getText());
            report(phone.deliverSms(pdu), "Message sent to the phone");
        });
        p.add(Theme.label("From"), at(0, 1));
        GridBagConstraints c = at(1, 1);
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        p.add(from, c);
        p.add(text, wide(2));
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        row.setOpaque(false);
        row.add(send);
        p.add(row, wide(3));
        return p;
    }

    private JPanel camera() {
        JPanel p = column();
        p.add(Theme.heading("Camera"), wide(0));
        JCheckBox live = Theme.check("The phone's camera sees this PC's webcam, live");
        live.setSelected(settings.getBool("webcam", false));
        javax.swing.JComboBox<String> which = new javax.swing.JComboBox<>();
        which.setFont(Theme.SMALL);
        Theme.style(which);
        which.setFocusable(false);
        String saved = settings.get("webcamName", "");
        if (!saved.isBlank()) which.addItem(saved);
        boolean[] listed = {false}, filling = {false};
        Runnable list = () -> {                       // asked of ffmpeg only when the user wants the webcam
            if (listed[0]) return;
            listed[0] = true;
            new Thread(() -> {
                java.util.List<String> found;
                String why = null;
                try {
                    found = nokiaemu.util.Webcam.cameras();
                } catch (java.io.IOException e) {
                    found = java.util.List.of();
                    why = e.getMessage();
                }
                java.util.List<String> names = found;
                String problem = why;
                javax.swing.SwingUtilities.invokeLater(() -> {
                    filling[0] = true;
                    Object chosen = which.getSelectedItem();
                    which.removeAllItems();
                    for (String n : names) which.addItem(n);
                    if (chosen != null && names.contains(chosen)) which.setSelectedItem(chosen);
                    filling[0] = false;
                    if (problem != null) say(problem, Theme.WARN);
                    else if (names.isEmpty()) say("No webcam was found on this PC.", Theme.WARN);
                });
            }, "webcam-list").start();
        };
        Runnable changed = () -> {
            if (filling[0]) return;
            if (live.isSelected()) list.run();
            String why = phone.setWebcam(live.isSelected(), (String) which.getSelectedItem());
            if (why != null) say(why, Theme.WARN);
            else if (live.isSelected()) say(phone.webcamRunning() ? "Starting the webcam..." : "The webcam starts with the phone.", Theme.OK);
            else say("Webcam off. The camera shows its picture again the next time Camera is opened.", Theme.OK);
        };
        live.addActionListener(e -> changed.run());
        which.addActionListener(e -> { if (live.isSelected()) changed.run(); });
        which.addPopupMenuListener(new javax.swing.event.PopupMenuListener() {
            @Override
            public void popupMenuWillBecomeVisible(javax.swing.event.PopupMenuEvent e) { list.run(); }

            @Override
            public void popupMenuWillBecomeInvisible(javax.swing.event.PopupMenuEvent e) { }

            @Override
            public void popupMenuCanceled(javax.swing.event.PopupMenuEvent e) { }
        });
        p.add(live, wide(1));
        p.add(Theme.label("Webcam"), at(0, 2));
        GridBagConstraints c = at(1, 2);
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        p.add(which, c);
        p.add(Theme.muted("<html>The viewfinder moves with the webcam and a photo is what it saw. Needs ffmpeg on this PC.<br>"
                + "Off: the camera sees the newest picture in phone-files\\camera (front camera: camera-front).<br>"
                + "The first time, restart the phone once so its memory gets the place for the live picture.</html>"), wide(3));
        return p;
    }

    private JPanel gps() {
        JPanel p = column();
        p.add(Theme.heading("GPS position  *"), wide(0));
        JCheckBox sky = Theme.check("The phone can see GPS satellites");
        sky.setSelected(settings.getBool("gps", true));
        JTextField where = Theme.field(GpsPosition.show(settings.get("gpsPosition", GpsPosition.DEFAULT)), 14);
        Runnable changed = () -> {
            String position;
            try {
                position = GpsPosition.parse(where.getText());
            } catch (IllegalArgumentException ex) {
                say(capital(ex.getMessage()) + ".", Theme.WARN);
                return;
            }
            boolean same = position.equals(settings.get("gpsPosition", GpsPosition.DEFAULT)) && sky.isSelected() == settings.getBool("gps", true);
            settings.set("gps", sky.isSelected());
            settings.set("gpsPosition", position);
            where.setEnabled(sky.isSelected());
            if (!same) needsRestart();
        };
        sky.addActionListener(e -> changed.run());
        where.addActionListener(e -> changed.run());
        where.addFocusListener(new java.awt.event.FocusAdapter() {
            @Override
            public void focusLost(java.awt.event.FocusEvent e) { changed.run(); }
        });
        where.setEnabled(sky.isSelected());
        p.add(sky, wide(1));
        p.add(Theme.label("Latitude, longitude"), at(0, 2));
        GridBagConstraints c = at(1, 2);
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        p.add(where, c);
        p.add(Theme.muted("<html>Where the phone thinks it is – paste a place from a map. See it on the phone<br>in Tools – Connectivity – GPS data – Position. Without satellites it keeps searching.</html>"), wide(3));
        return p;
    }

    private JPanel wlan() {
        JPanel p = column();
        p.add(Theme.heading("WLAN"), wide(0));
        JCheckBox nearby = Theme.check("Show the WLAN networks around this PC on the phone");
        nearby.setSelected(settings.getBool("wlanNearby", false));
        JTextField key = Theme.field(settings.get("wlanKey", WlanNetworks.DEFAULT_KEY), 14);
        JButton refresh = Theme.button("Look again", false);
        JLabel result = Theme.muted(" ");
        Runnable look = () -> {
            boolean on = nearby.isSelected();
            String k = settings.get("wlanKey", WlanNetworks.DEFAULT_KEY);
            refresh.setEnabled(false);
            result.setText(on ? "Asking Windows for the networks..." : " ");
            Thread t = new Thread(() -> {
                String said = WlanNetworks.update(phone.filesDir().resolve("wlan-networks.json"), on, k);
                javax.swing.SwingUtilities.invokeLater(() -> {
                    result.setText(said);
                    refresh.setEnabled(nearby.isSelected());
                });
            }, "wlan-networks");
            t.setDaemon(true);
            t.start();
        };
        Runnable keyChanged = () -> {
            String k = key.getText();
            if (k.equals(settings.get("wlanKey", WlanNetworks.DEFAULT_KEY))) return;
            if (!WlanNetworks.validKey(k)) {
                say("A WLAN key has 8 to 63 letters, digits or signs.", Theme.WARN);
                return;
            }
            settings.set("wlanKey", k);
            if (nearby.isSelected()) look.run();
        };
        nearby.addActionListener(e -> {
            settings.set("wlanNearby", nearby.isSelected());
            key.setEnabled(nearby.isSelected());
            look.run();
        });
        refresh.addActionListener(e -> look.run());
        key.addActionListener(e -> keyChanged.run());
        key.addFocusListener(new java.awt.event.FocusAdapter() {
            @Override
            public void focusLost(java.awt.event.FocusEvent e) { keyChanged.run(); }
        });
        key.setEnabled(nearby.isSelected());
        refresh.setEnabled(nearby.isSelected());
        p.add(nearby, wide(1));
        p.add(Theme.label("Key for protected ones"), at(0, 2));
        GridBagConstraints c = at(1, 2);
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        p.add(key, c);
        p.add(refresh, at(2, 2));
        p.add(result, wide(3));
        p.add(Theme.muted("<html>The phone always finds \"Nokia Emulator\" (open) and \"Nokia Emulator WPA2\" (key: nokiaemu).<br>"
                + "Networks around the PC appear with their real names and signal, those the phone's 2.4 GHz<br>"
                + "radio could see. They are copies: the phone goes online through this PC, and a protected<br>"
                + "one opens with the key above, not its real key. Your own list: phone-files\\wlan-networks.json.</html>"), wide(4));
        return p;
    }

    private JPanel soundAndClock(PhoneProfile profile) {
        JPanel p = column();
        p.add(Theme.heading("Sound and clock  *"), wide(0));
        JCheckBox sound = Theme.check("Play the phone's sound on this PC");
        sound.setSelected(settings.getBool("sound", true));
        sound.addActionListener(e -> {
            settings.set("sound", sound.isSelected());
            needsRestart();
        });
        JCheckBox mic = Theme.check("The phone's recorders hear this PC's microphone");
        mic.setSelected(settings.getBool("microphone", false));
        mic.setEnabled(sound.isSelected());           // the engine reaches the microphone the way its sound goes
        mic.addActionListener(e -> {
            settings.set("microphone", mic.isSelected());
            needsRestart();
        });
        sound.addActionListener(e -> mic.setEnabled(sound.isSelected()));
        JButton clock = Theme.button("Set the phone's clock to the PC's", false);
        clock.addActionListener(e -> {
            settings.set("clockNow", true);
            needsRestart();
        });
        p.add(sound, wide(1));
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        row.setOpaque(false);
        row.add(clock);
        int y = 2;
        if (profile.has("microphone")) {
            p.add(mic, wide(y++));
            p.add(Theme.muted("<html>For Voice recorder" + (profile.names("clip-sound") ? " and the sound of video clips" : "")
                    + ". Off, they record silence. The microphone is<br>opened only while the phone records; calls do not use this switch.</html>"), wide(y++));
        }
        p.add(row, wide(y));
        return p;
    }

    private JPanel slide(PhoneProfile profile) {
        JPanel p = column();
        p.add(Theme.heading(profile.touch ? "How the phone is held" : "Slide"), wide(0));
        ButtonGroup g = new ButtonGroup();
        int y = 1;
        for (PhoneProfile.State s : profile.states) {
            JRadioButton r = new JRadioButton(s.label(), s == phone.currentState());
            r.setFont(Theme.BODY);
            r.setForeground(Theme.TEXT);
            r.setOpaque(false);
            r.setFocusPainted(false);
            r.addActionListener(e -> phone.showState(s.name()));
            g.add(r);
            p.add(r, wide(y++));
        }
        return p;
    }

    private JPanel apps() {
        JPanel p = column();
        p.add(Theme.heading("Apps"), wide(0));
        JButton open = Theme.button("Install apps...", false);
        open.addActionListener(e -> phone.showInstaller());
        p.add(open, at(0, 1));
        p.add(Theme.muted("Java (.jar) and Symbian (.sis, .sisx) apps from this PC"), at(1, 1));
        return p;
    }

    private JPanel notYet(PhoneProfile profile) {
        JPanel p = column();
        p.add(Theme.heading("Not available yet"), wide(0));
        if (!profile.has("bluetooth")) {
            p.add(Theme.muted("<html>The engine cannot do these for this phone yet, so there is nothing to switch:<br>"
                    + (profile.has("wlan") ? "Bluetooth · FM radio · sound in video clips.<br>"
                            : profile.has("gps") ? "Bluetooth · WLAN · FM radio · sound in video clips.<br>"
                            : profile.has("camera") ? "GPS · Bluetooth · WLAN · FM radio · sound in video clips.<br>"
                            : "camera · GPS · Bluetooth · WLAN · FM radio.<br>")
                    + (!profile.touch ? "" : "The screen is the touch screen: click and drag on it with the mouse.<br>"
                    + "When the phone has turned its light off, a click on the screen brings it back. Ctrl+L is the lock switch.<br>"
                    + "Some things take seconds on this phone, the dialler most of all.") + "</html>"), wide(1));
            return p;
        }
        JLabel l = Theme.muted("<html>The engine cannot do these yet, so there is nothing to switch:<br>"
                + (profile.has("camera") && !profile.names("clip-sound") ? "sound in recorded video clips ·<br>" : "")
                + "the phone's own volume and mute in calls ·<br>"
                + (profile.states.stream().anyMatch(s -> s.accel() != null) ? "" : "turning the phone (accelerometer) ·<br>")
                + "Bluetooth headsets and the PC's own Bluetooth (files go to and from a virtual \"My PC\") ·<br>"
                + "USB (use \"Files for the phone...\" in the phone's right-click menu instead).<br>"
                + "Internet: with the SIM in, make an access point on the phone once (Tools – Settings –<br>"
                + "Connection – Access points, name: internet) and pick it when the browser asks.<br>"
                + (profile.unlockKey() == null ? "" : "Locked keys: " + profile.unlockText() + " – or use<br>\"Unlock keys\" in the phone's right-click menu.")
                + (!profile.touch ? "" : "The screen is the touch screen: click and drag on it with the mouse.<br>"
                + "When the phone has turned its light off, a click on the screen brings it back. Ctrl+L is the lock switch.<br>"
                + "Some things take seconds on this phone, the dialler most of all.") + "</html>");
        p.add(l, wide(1));
        return p;
    }

    // ------------------------------------------------------------------ feedback

    private void needsRestart() {
        restartNote.setText("Changes are waiting for a restart of the phone.");
        restart.setEnabled(true);
    }

    /** error == null means the phone took it. */
    private void report(String error, String okText) {
        if (error == null) say(okText + ".", Theme.OK);
        else say(error, Theme.WARN);
    }

    /** Something the user should know, from outside this window. */
    void notice(String text) { say(text, Theme.MUTED); }

    private void say(String text, Color colour) {
        status.setForeground(colour);
        status.setText(text);
        if (statusTimer != null) statusTimer.stop();
        statusTimer = new Timer(6000, e -> status.setText(" "));
        statusTimer.setRepeats(false);
        statusTimer.start();
    }

    private static String capital(String s) {
        return s == null || s.isEmpty() ? "" : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
