package nokiaemu.ui;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.RenderingHints;

import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.border.Border;
import javax.swing.plaf.basic.BasicComboBoxUI;
import javax.swing.plaf.basic.BasicScrollBarUI;

/** The app's look: one dark palette and a few ready-made controls, so every window matches. */
final class Theme {
    static final Color BG = new Color(0x16181d);
    static final Color CARD = new Color(0x20232a);
    static final Color CARD_HI = new Color(0x2a2e37);
    static final Color LINE = new Color(0x343945);
    static final Color TEXT = new Color(0xe8eaee);
    static final Color MUTED = new Color(0x9aa1ae);
    static final Color ACCENT = new Color(0x2f8fff);
    static final Color ACCENT_HI = new Color(0x55a6ff);
    static final Color OK = new Color(0x4ccb7a);
    static final Color WARN = new Color(0xf0b34a);

    static final Font BODY = new Font("Segoe UI", Font.PLAIN, 13);
    static final Font SMALL = new Font("Segoe UI", Font.PLAIN, 12);
    static final Font BOLD = new Font("Segoe UI", Font.BOLD, 13);
    static final Font TITLE = new Font("Segoe UI Semibold", Font.PLAIN, 20);
    static final Font HEAD = new Font("Segoe UI Semibold", Font.PLAIN, 14);
    static final Font ICONS = new Font("Segoe MDL2 Assets", Font.PLAIN, 15);

    private Theme() { }

    static JLabel label(String text) {
        JLabel l = new JLabel(text);
        l.setFont(BODY);
        l.setForeground(TEXT);
        return l;
    }

    static JLabel muted(String text) {
        JLabel l = new JLabel(text);
        l.setFont(SMALL);
        l.setForeground(MUTED);
        return l;
    }

    static JLabel heading(String text) {
        JLabel l = new JLabel(text);
        l.setFont(HEAD);
        l.setForeground(TEXT);
        return l;
    }

    static JCheckBox check(String text) {
        JCheckBox c = new JCheckBox(text);
        c.setFont(BODY);
        c.setForeground(TEXT);
        c.setOpaque(false);
        c.setFocusPainted(false);
        return c;
    }

    static JTextField field(String text, int columns) {
        JTextField f = new JTextField(text, columns);
        style(f);
        return f;
    }

    static void style(javax.swing.text.JTextComponent f) {
        f.setFont(BODY);
        f.setForeground(TEXT);
        f.setBackground(new Color(0x14161a));
        f.setCaretColor(TEXT);
        f.setSelectionColor(ACCENT);
        f.setSelectedTextColor(Color.WHITE);
        f.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE), BorderFactory.createEmptyBorder(5, 7, 5, 7)));
    }

    /** A rounded panel on the window background. */
    static JPanel card() {
        JPanel p = new JPanel() {
            @Override
            protected void paintComponent(Graphics g0) {
                Graphics2D g = (Graphics2D) g0.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(CARD);
                g.fillRoundRect(0, 0, getWidth(), getHeight(), 14, 14);
                g.setColor(LINE);
                g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 14, 14);
                g.dispose();
            }
        };
        p.setOpaque(false);
        p.setBorder(pad(14, 16, 14, 16));
        return p;
    }

    static Border pad(int t, int l, int b, int r) {
        return BorderFactory.createEmptyBorder(t, l, b, r);
    }

    /** A flat rounded button; primary = filled with the accent colour. */
    static JButton button(String text, boolean primary) {
        JButton b = new JButton(text) {
            @Override
            protected void paintComponent(Graphics g0) {
                Graphics2D g = (Graphics2D) g0.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
                boolean over = getModel().isRollover(), down = getModel().isArmed() && getModel().isPressed();
                Color fill = primary ? (down ? ACCENT.darker() : over ? ACCENT_HI : ACCENT) : (down ? LINE : over ? CARD_HI : CARD);
                if (!isEnabled()) fill = new Color(0x2a2d34);
                g.setColor(fill);
                g.fillRoundRect(0, 0, getWidth(), getHeight(), 10, 10);
                if (!primary) {
                    g.setColor(LINE);
                    g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
                }
                g.setFont(getFont());
                g.setColor(!isEnabled() ? MUTED.darker() : primary ? Color.WHITE : TEXT);
                java.awt.FontMetrics fm = g.getFontMetrics();
                g.drawString(getText(), (getWidth() - fm.stringWidth(getText())) / 2, (getHeight() + fm.getAscent() - fm.getDescent()) / 2);
                g.dispose();
            }
        };
        b.setFont(BOLD);
        b.setContentAreaFilled(false);
        b.setBorderPainted(false);
        b.setFocusPainted(false);
        b.setOpaque(false);
        b.setRolloverEnabled(true);
        b.setMargin(new Insets(7, 16, 7, 16));
        b.setBorder(pad(8, 16, 8, 16));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return b;
    }

    /** A slim dark scroll bar without arrow buttons. */
    static void style(JScrollPane s) {
        for (JScrollBar bar : new JScrollBar[] {s.getVerticalScrollBar(), s.getHorizontalScrollBar()}) {
            bar.setUI(new BasicScrollBarUI() {
                @Override protected void configureScrollBarColors() { trackColor = BG; }
                @Override protected JButton createDecreaseButton(int o) { return none(); }
                @Override protected JButton createIncreaseButton(int o) { return none(); }
                private JButton none() {
                    JButton b = new JButton();
                    b.setPreferredSize(new Dimension(0, 0));
                    return b;
                }
                @Override protected void paintTrack(Graphics g, JComponent c, Rectangle r) {
                    g.setColor(BG);
                    g.fillRect(r.x, r.y, r.width, r.height);
                }
                @Override protected void paintThumb(Graphics g, JComponent c, Rectangle r) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g2.setColor(isDragging || isThumbRollover() ? MUTED : LINE);
                    g2.fillRoundRect(r.x + 3, r.y + 3, r.width - 6, r.height - 6, 6, 6);
                    g2.dispose();
                }
            });
            bar.setPreferredSize(bar.getOrientation() == JScrollBar.VERTICAL ? new Dimension(12, 0) : new Dimension(0, 12));
            bar.setBackground(BG);
            bar.setBorder(null);
        }
    }

    /** A drop-down list in the look of the text fields. */
    static void style(JComboBox<?> c) {
        Color field = new Color(0x14161a);
        c.setUI(new BasicComboBoxUI() {
            @Override protected JButton createArrowButton() {
                JButton b = new JButton() {
                    @Override protected void paintComponent(Graphics g) {
                        g.setColor(field);
                        g.fillRect(0, 0, getWidth(), getHeight());
                        Graphics2D g2 = (Graphics2D) g.create();
                        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                        g2.setStroke(new java.awt.BasicStroke(1.4f));
                        g2.setColor(MUTED);
                        int x = getWidth() / 2, y = getHeight() / 2;
                        g2.drawPolyline(new int[] {x - 4, x, x + 4}, new int[] {y - 2, y + 2, y - 2}, 3);
                        g2.dispose();
                    }
                };
                b.setBorder(null);
                return b;
            }
            @Override public void paintCurrentValueBackground(Graphics g, Rectangle r, boolean focus) {
                g.setColor(field);
                g.fillRect(r.x, r.y, r.width, r.height);
            }
        });
        c.setRenderer(new DefaultListCellRenderer() {
            @Override public java.awt.Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean on, boolean focus) {
                super.getListCellRendererComponent(l, v, i, on, false);
                putClientProperty("html.disable", Boolean.TRUE);        // a camera's name is only ever text
                setBackground(on && i >= 0 ? ACCENT : field);
                setForeground(TEXT);
                setBorder(BorderFactory.createEmptyBorder(4, 7, 4, 7));
                return this;
            }
        });
        c.setForeground(TEXT);
        c.setBackground(field);
        c.setBorder(BorderFactory.createLineBorder(LINE));
        c.setPreferredSize(new Dimension(Math.max(120, c.getPreferredSize().width), 28));      // also while it is empty
    }

    static void opaqueBackground(JComponent c) {
        c.setOpaque(true);
        c.setBackground(BG);
    }
}
