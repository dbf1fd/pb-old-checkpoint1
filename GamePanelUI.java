import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

public class GamePanelUI extends JFrame {

    // Mobile DPI / density scale (1.0f = 160dpi baseline dp; on Android = resources.displayMetrics.density)
    private static final float DENSITY = 1.0f;
    private static int dp(float v) { return Math.round(v * DENSITY); }

    // Mobile-safe compact panel sizes (fits 360dp portrait & landscape phone screens)
    private static final int LOGIN_W = dp(310), LOGIN_H = dp(435);
    private static final int MENU_W  = dp(310), MENU_H  = dp(355);
    private static final int PILL_SZ = dp(48);

    private static final Color BG_PANEL_TOP = new Color(4, 14, 34, 242);
    private static final Color BG_PANEL_BOT = new Color(2, 8, 22, 248);
    private static final Color ROW_BG = new Color(7, 22, 50, 215);
    private static final Color ROW_HOVER = new Color(14, 42, 92, 238);
    private static final Color CYAN_BRIGHT = new Color(0, 229, 255);
    private static final Color CYAN_MID = new Color(0, 150, 255);
    private static final Color BORDER_DIM = new Color(25, 130, 220, 190);
    private static final Color TEXT_WHITE = new Color(242, 249, 255);
    private static final Color TEXT_MUTED = new Color(150, 195, 235);

    private static final Font FONT_THAI_BOLD = pickThaiFont(Font.BOLD, dp(13));
    private static final Font FONT_THAI_SUB = pickThaiFont(Font.PLAIN, dp(10));
    private static final Font FONT_THAI_INPUT = pickThaiFont(Font.PLAIN, dp(12.5f));
    private static final Font FONT_TITLE = new Font("Segoe UI", Font.BOLD | Font.ITALIC, dp(21));
    private static final Font FONT_MENU_TITLE = new Font("Segoe UI", Font.BOLD | Font.ITALIC, dp(17));
    private static final Font FONT_TRACKING = new Font("Segoe UI", Font.BOLD, dp(8.5f));

    private final Map<String, BufferedImage> assets = new HashMap<>();
    private final CardLayout cardLayout = new CardLayout();
    private final JPanel rootCards = new JPanel(cardLayout);

    private boolean espEnabled = true;
    private boolean isThai = true;
    private float timeSec = 0f;
    private Point dragOffset;
    private boolean showConfirm = false;
    private String lastOpenCard = "LOGIN";

    private JTextField keyField;
    private CyberEnterButton enterBtn;
    private AssetMenuRow loginUnbanBtn;
    private AssetMenuRow espRow;
    private AssetMenuRow menuUnbanRow;
    private AssetMenuRow logoutRow;
    private AssetMenuRow exitRow;
    private JButton loginLangBtn, menuLangBtn;
    private JButton loginMinBtn, menuMinBtn;

    private String t(String th, String en) { return isThai ? th : en; }

    private void toggleLanguage() {
        String oldPh = t("ใส่คีย์ของคุณที่นี่...", "Enter your key here...");
        boolean wasPlaceholder = keyField.getText().equals(oldPh) || keyField.getText().trim().isEmpty();
        isThai = !isThai;
        String newPh = t("ใส่คีย์ของคุณที่นี่...", "Enter your key here...");
        if (wasPlaceholder) {
            keyField.setText(newPh);
            keyField.setForeground(TEXT_MUTED);
        }
        enterBtn.setLabel(t("เข้าสู่เกม", "ENTER GAME"));
        loginUnbanBtn.setTexts("UNBAN BROWSER", t("ล้างแคช/คุกกี้/ข้อมูลเว็บ", "Clear cache / cookies / web data"));
        espRow.setTexts(t("ESP: ON/OFF (สลับ)", "ESP: ON/OFF (Toggle)"), null);
        menuUnbanRow.setTexts("UNBAN BROWSER", t("ล้างแคช/คุกกี้/ข้อมูลเว็บ", "Clear cache / cookies / web data"));
        logoutRow.setTexts(t("ออกจากเกม • กลับหน้าใส่คีย์", "Exit Game • Back to Key"), null);
        exitRow.setTexts(t("ปิดแอป", "Close App"), null);
        String langLabel = isThai ? "TH" : "EN";
        loginLangBtn.setText(langLabel);
        menuLangBtn.setText(langLabel);
        String minLabel = t("— หุบ", "— Hide");
        loginMinBtn.setText(minLabel);
        menuMinBtn.setText(minLabel);
        repaint();
    }

    private final List<SparkParticle> sparks = new ArrayList<>();
    private final List<ClickBurst> bursts = new ArrayList<>();
    private final Random rng = new Random();

    private static class SparkParticle {
        float x, y, vy, size, alpha, phase;
    }

    private static class ClickBurst {
        int x, y;
        float progress;
        ClickBurst(int x, int y) { this.x = x; this.y = y; this.progress = 0f; }
    }

    public GamePanelUI() {
        loadAssets();
        initSparks();

        setTitle("GAME PANEL (Mobile dp)");
        setUndecorated(true);
        setBackground(new Color(0, 0, 0, 0));
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setAlwaysOnTop(true);

        rootCards.setOpaque(false);
        rootCards.add(buildLoginPanel(), "LOGIN");
        rootCards.add(buildMenuPanel(), "MENU");
        rootCards.add(buildPillPanel(), "PILL");

        JLayeredPane layered = new JLayeredPane() {
            @Override
            public void doLayout() {
                int w = getWidth(), h = getHeight();
                rootCards.setBounds(0, 0, w, h);
                overlayLayer.setBounds(0, 0, w, h);
            }
        };
        layered.setOpaque(false);
        layered.add(rootCards, JLayeredPane.DEFAULT_LAYER);
        layered.add(overlayLayer, JLayeredPane.POPUP_LAYER);

        setContentPane(layered);
        setSize(LOGIN_W, LOGIN_H);
        setLocationRelativeTo(null);

        Toolkit.getDefaultToolkit().addAWTEventListener(event -> {
            if (event instanceof MouseEvent) {
                MouseEvent me = (MouseEvent) event;
                if (me.getID() == MouseEvent.MOUSE_PRESSED && SwingUtilities.isDescendingFrom(me.getComponent(), GamePanelUI.this)) {
                    Point pt = SwingUtilities.convertPoint(me.getComponent(), me.getPoint(), overlayLayer);
                    synchronized (bursts) {
                        bursts.add(new ClickBurst(pt.x, pt.y));
                    }
                }
            }
        }, AWTEvent.MOUSE_EVENT_MASK);

        MouseAdapter dragger = new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) { dragOffset = e.getPoint(); }
            @Override public void mouseDragged(MouseEvent e) {
                if (dragOffset != null) {
                    Point p = e.getLocationOnScreen();
                    setLocation(p.x - dragOffset.x, p.y - dragOffset.y);
                }
            }
        };
        addMouseListener(dragger);
        addMouseMotionListener(dragger);

        new Timer(16, e -> {
            timeSec += 0.016f;
            updateSparks();
            synchronized (bursts) {
                Iterator<ClickBurst> it = bursts.iterator();
                while (it.hasNext()) {
                    ClickBurst b = it.next();
                    b.progress += 0.06f;
                    if (b.progress >= 1f) it.remove();
                }
            }
            repaint();
        }).start();
    }

    private void initSparks() {
        for (int i = 0; i < 18; i++) {
            SparkParticle sp = new SparkParticle();
            sp.x = rng.nextFloat();
            sp.y = rng.nextFloat();
            sp.vy = 0.0022f + rng.nextFloat() * 0.0036f;
            sp.size = dp(2) + rng.nextFloat() * dp(3);
            sp.alpha = 0.35f + rng.nextFloat() * 0.65f;
            sp.phase = rng.nextFloat() * 6.28f;
            sparks.add(sp);
        }
    }

    private void updateSparks() {
        for (SparkParticle sp : sparks) {
            sp.y -= sp.vy;
            sp.x += (float) Math.sin(timeSec * 1.6f + sp.phase) * 0.0007f;
            if (sp.y < -0.05f) {
                sp.y = 1.05f;
                sp.x = 0.08f + rng.nextFloat() * 0.84f;
            }
        }
    }

    private void loadAssets() {
        File dir = new File("assets");
        if (!dir.isDirectory()) return;
        File[] files = dir.listFiles((d, name) -> name.endsWith(".png"));
        if (files == null) return;
        for (File f : files) {
            try {
                String key = f.getName().substring(0, f.getName().length() - 4);
                assets.put(key, ImageIO.read(f));
            } catch (Exception ignored) {}
        }
    }

    private BufferedImage img(String key) {
        return assets.get(key);
    }

    // ==================== OVERLAY (CLICK VFX + CONFIRM DIALOG) ====================

    private final JPanel overlayLayer = new JPanel(null) {
        private final Rectangle cancelRect = new Rectangle();
        private final Rectangle confirmRect = new Rectangle();
        private final Rectangle closeRect = new Rectangle();

        {
            setOpaque(false);
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    if (!showConfirm) return;
                    Point p = e.getPoint();
                    if (cancelRect.contains(p) || closeRect.contains(p)) {
                        showConfirm = false;
                        repaint();
                    } else if (confirmRect.contains(p)) {
                        showConfirm = false;
                        switchMode("LOGIN", LOGIN_W, LOGIN_H);
                    }
                }
            });
        }

        @Override
        public boolean contains(int x, int y) {
            return showConfirm;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            enableAA(g2);

            BufferedImage star = img("vfx_star");
            synchronized (bursts) {
                for (ClickBurst b : bursts) {
                    float inv = 1f - b.progress;
                    int r = (int) (dp(8) + b.progress * dp(36));
                    g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, inv * 0.8f));
                    g2.setColor(CYAN_BRIGHT);
                    g2.setStroke(new BasicStroke(1.8f * inv + 0.5f));
                    g2.drawOval(b.x - r, b.y - r, r * 2, r * 2);
                    if (star != null) {
                        int sz = (int) (dp(18) + b.progress * dp(28));
                        g2.drawImage(star, b.x - sz / 2, b.y - sz / 2, sz, sz, null);
                    }
                }
            }
            g2.setComposite(AlphaComposite.SrcOver);

            if (showConfirm) {
                g2.setColor(new Color(2, 6, 18, 185));
                g2.fillRect(0, 0, getWidth(), getHeight());

                if (isThai && img("dialog_confirm") != null) {
                    BufferedImage dlg = img("dialog_confirm");
                    int dw = Math.min(getWidth() - dp(24), dp(265));
                    int dh = (int) (dw * ((double) dlg.getHeight() / dlg.getWidth()));
                    int dx = (getWidth() - dw) / 2;
                    int dy = (getHeight() - dh) / 2;
                    g2.drawImage(dlg, dx, dy, dw, dh, null);

                    closeRect.setBounds(dx + dw - dp(34), dy + dp(6), dp(28), dp(28));
                    cancelRect.setBounds(dx + (int) (dw * 0.08), dy + (int) (dh * 0.66), (int) (dw * 0.40), (int) (dh * 0.24));
                    confirmRect.setBounds(dx + (int) (dw * 0.52), dy + (int) (dh * 0.66), (int) (dw * 0.40), (int) (dh * 0.24));
                } else {
                    int dw = Math.min(getWidth() - dp(24), dp(265));
                    int dh = dp(165);
                    int dx = (getWidth() - dw) / 2;
                    int dy = (getHeight() - dh) / 2;
                    Shape box = chamferRect(dx, dy, dw, dh, dp(12));
                    g2.setPaint(new GradientPaint(dx, dy, BG_PANEL_TOP, dx, dy + dh, BG_PANEL_BOT));
                    g2.fill(box);
                    drawNeonBorder(g2, box, CYAN_BRIGHT, 1.8f);

                    BufferedImage emb = img("emblem_big");
                    if (emb != null) {
                        int ew = dp(52), eh = (int) (ew * ((double) emb.getHeight() / emb.getWidth()));
                        g2.drawImage(emb, dx + (dw - ew) / 2, dy + dp(6), ew, eh, null);
                    }

                    closeRect.setBounds(dx + dw - dp(30), dy + dp(6), dp(24), dp(24));
                    g2.setColor(TEXT_MUTED);
                    g2.setStroke(new BasicStroke(1.8f));
                    g2.drawLine(closeRect.x + dp(6), closeRect.y + dp(6), closeRect.x + dp(16), closeRect.y + dp(16));
                    g2.drawLine(closeRect.x + dp(16), closeRect.y + dp(6), closeRect.x + dp(6), closeRect.y + dp(16));

                    g2.setColor(TEXT_WHITE);
                    g2.setFont(FONT_THAI_BOLD.deriveFont((float) dp(14)));
                    drawCenteredString(g2, "Confirm Exit", dx, dy + dp(70), dw);

                    g2.setColor(TEXT_MUTED);
                    g2.setFont(FONT_THAI_SUB.deriveFont((float) dp(11)));
                    drawCenteredString(g2, "Are you sure you want to exit?", dx, dy + dp(90), dw);

                    int bw = dp(104), bh = dp(34);
                    cancelRect.setBounds(dx + dp(20), dy + dp(114), bw, bh);
                    confirmRect.setBounds(dx + dw - dp(20) - bw, dy + dp(114), bw, bh);

                    Shape cS = chamferRect(cancelRect.x, cancelRect.y, bw, bh, dp(7));
                    g2.setColor(new Color(28, 38, 56));
                    g2.fill(cS);
                    drawNeonBorder(g2, cS, new Color(110, 130, 160), 1.3f);
                    g2.setColor(TEXT_WHITE);
                    g2.setFont(FONT_THAI_BOLD);
                    drawCenteredString(g2, "Cancel", cancelRect.x, cancelRect.y + dp(21), bw);

                    Shape okS = chamferRect(confirmRect.x, confirmRect.y, bw, bh, dp(7));
                    g2.setPaint(new GradientPaint(confirmRect.x, confirmRect.y, CYAN_BRIGHT, confirmRect.x, confirmRect.y + bh, new Color(0, 88, 210)));
                    g2.fill(okS);
                    drawNeonBorder(g2, okS, Color.WHITE, 1.4f);
                    g2.setColor(Color.WHITE);
                    drawCenteredString(g2, "Confirm", confirmRect.x, confirmRect.y + dp(21), bw);
                }
            }

            g2.dispose();
        }
    };

    // ==================== LOGIN PANEL (310dp x 435dp) ====================

    private JPanel buildLoginPanel() {
        AssetFramePanel panel = new AssetFramePanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBorder(new EmptyBorder(dp(12), dp(20), dp(18), dp(20)));

        JPanel topBar = new JPanel(new BorderLayout());
        topBar.setOpaque(false);
        topBar.setMaximumSize(new Dimension(Integer.MAX_VALUE, dp(24)));
        loginLangBtn = createTopBadgeButton("TH", dp(36), this::toggleLanguage);
        loginMinBtn = createTopBadgeButton("— หุบ", dp(52), () -> switchMode("PILL", PILL_SZ, PILL_SZ));
        topBar.add(loginLangBtn, BorderLayout.WEST);
        topBar.add(loginMinBtn, BorderLayout.EAST);
        panel.add(topBar);

        JPanel header = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                enableAA(g2);
                int cx = getWidth() / 2;
                int cy = dp(52);

                BufferedImage elecRing = img("vfx_ring_electric");
                if (elecRing != null) {
                    drawRotated(g2, elecRing, cx, cy, dp(126), dp(126), timeSec * 0.7f, 0.72f);
                }

                BufferedImage reticle = img("vfx_reticle_hud");
                if (reticle != null) {
                    drawRotated(g2, reticle, cx, cy, dp(104), dp(104), -timeSec * 0.45f, 0.55f);
                }

                BufferedImage beam = img("vfx_beam_h");
                if (beam != null) {
                    float a = 0.45f + 0.30f * (float) Math.sin(timeSec * 2.5f);
                    g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, a));
                    g2.drawImage(beam, cx - dp(115), cy - dp(28), dp(230), dp(56), null);
                    g2.setComposite(AlphaComposite.SrcOver);
                }

                BufferedImage emb = img("emblem_big");
                if (emb != null) {
                    int floatY = (int) (Math.sin(timeSec * 2.2f) * dp(2));
                    int ew = dp(136);
                    int eh = (int) (ew * ((double) emb.getHeight() / emb.getWidth()));
                    g2.drawImage(emb, cx - ew / 2, dp(2) + floatY, ew, eh, null);
                }

                g2.setFont(FONT_TITLE);
                FontMetrics fm = g2.getFontMetrics();
                String s1 = "GAME ";
                String s2 = "PANEL";
                int totalW = fm.stringWidth(s1 + s2);
                int startX = cx - totalW / 2;
                int baseY = dp(128);

                g2.setColor(new Color(0, 210, 255, 95));
                g2.drawString(s1 + s2, startX, baseY + 1);
                g2.setColor(TEXT_WHITE);
                g2.drawString(s1, startX, baseY);
                g2.setPaint(new GradientPaint(startX + fm.stringWidth(s1), baseY - dp(18), CYAN_BRIGHT,
                        startX + totalW, baseY, new Color(30, 145, 255)));
                g2.drawString(s2, startX + fm.stringWidth(s1), baseY);

                g2.setFont(FONT_TRACKING);
                g2.setColor(TEXT_MUTED);
                drawCenteredString(g2, "PLAY  •  CONTROL  •  WIN", 0, dp(144), getWidth());
                g2.setColor(new Color(0, 190, 255, 130));
                g2.drawLine(cx - dp(95), dp(141), cx - dp(65), dp(141));
                g2.drawLine(cx + dp(65), dp(141), cx + dp(95), dp(141));
                g2.dispose();
            }
        };
        header.setOpaque(false);
        header.setPreferredSize(new Dimension(dp(260), dp(152)));
        header.setMaximumSize(new Dimension(Integer.MAX_VALUE, dp(152)));
        panel.add(header);

        panel.add(Box.createVerticalStrut(dp(6)));

        // Key Input Box (40dp)
        JPanel inputWrap = new JPanel(new BorderLayout(dp(8), 0)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                enableAA(g2);
                Shape s = chamferRect(1, 1, getWidth() - 2, getHeight() - 2, dp(8));
                g2.setColor(ROW_BG);
                g2.fill(s);
                drawNeonBorder(g2, s, BORDER_DIM, 1.3f);
                BufferedImage kIcon = img("icon_key");
                if (kIcon != null) {
                    int isz = dp(20);
                    g2.drawImage(kIcon, dp(10), (getHeight() - isz) / 2, isz, isz, null);
                }
                g2.dispose();
            }
        };
        inputWrap.setOpaque(false);
        inputWrap.setBorder(new EmptyBorder(dp(4), dp(36), dp(4), dp(10)));
        inputWrap.setMaximumSize(new Dimension(Integer.MAX_VALUE, dp(40)));
        inputWrap.setPreferredSize(new Dimension(dp(260), dp(40)));

        keyField = new JTextField();
        keyField.setOpaque(false);
        keyField.setBorder(null);
        keyField.setForeground(TEXT_WHITE);
        keyField.setCaretColor(CYAN_BRIGHT);
        keyField.setFont(FONT_THAI_INPUT);
        setupPlaceholder(keyField, "ใส่คีย์ของคุณที่นี่...");
        inputWrap.add(keyField, BorderLayout.CENTER);
        panel.add(inputWrap);

        panel.add(Box.createVerticalStrut(dp(12)));

        // Primary CTA: เข้าสู่เกม (44dp)
        enterBtn = new CyberEnterButton("เข้าสู่เกม", () -> switchMode("MENU", MENU_W, MENU_H));
        enterBtn.setMaximumSize(new Dimension(Integer.MAX_VALUE, dp(44)));
        enterBtn.setPreferredSize(new Dimension(dp(260), dp(44)));
        panel.add(enterBtn);

        // Diamond divider (22dp)
        JPanel divider = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                enableAA(g2);
                int cx = getWidth() / 2, cy = getHeight() / 2;
                g2.setColor(new Color(0, 180, 255, 110));
                g2.drawLine(dp(10), cy, cx - dp(12), cy);
                g2.drawLine(cx + dp(12), cy, getWidth() - dp(10), cy);
                Polygon d = new Polygon(new int[]{cx, cx + dp(5), cx, cx - dp(5)}, new int[]{cy - dp(5), cy, cy + dp(5), cy}, 4);
                g2.setColor(CYAN_BRIGHT);
                g2.setStroke(new BasicStroke(1.5f));
                g2.drawPolygon(d);
                g2.fillOval(cx - 2, cy - 2, 4, 4);
                g2.dispose();
            }
        };
        divider.setOpaque(false);
        divider.setPreferredSize(new Dimension(dp(260), dp(22)));
        divider.setMaximumSize(new Dimension(Integer.MAX_VALUE, dp(22)));
        panel.add(divider);

        // UNBAN BROWSER (48dp)
        loginUnbanBtn = new AssetMenuRow("UNBAN BROWSER", "ล้างแคช/คุกกี้/ข้อมูลเว็บ", img("icon_trash"), true, () -> {});
        loginUnbanBtn.setMaximumSize(new Dimension(Integer.MAX_VALUE, dp(48)));
        loginUnbanBtn.setPreferredSize(new Dimension(dp(260), dp(48)));
        panel.add(loginUnbanBtn);

        return panel;
    }

    // ==================== MENU PANEL (310dp x 355dp) ====================

    private JPanel buildMenuPanel() {
        AssetFramePanel panel = new AssetFramePanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBorder(new EmptyBorder(dp(12), dp(18), dp(14), dp(18)));

        JPanel header = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                enableAA(g2);

                BufferedImage reticle = img("vfx_ring_cyber");
                if (reticle != null) {
                    drawRotated(g2, reticle, dp(34), getHeight() / 2, dp(60), dp(60), timeSec * 0.8f, 0.55f);
                }

                BufferedImage emb = img("emblem_big");
                if (emb != null) {
                    int ew = dp(64);
                    int eh = (int) (ew * ((double) emb.getHeight() / emb.getWidth()));
                    g2.drawImage(emb, dp(2), (getHeight() - eh) / 2, ew, eh, null);
                }

                int cx = getWidth() / 2 + dp(2);
                g2.setFont(FONT_MENU_TITLE);
                FontMetrics fm = g2.getFontMetrics();
                String s1 = "GAME ";
                String s2 = "PANEL";
                int w = fm.stringWidth(s1 + s2);
                int sx = cx - w / 2;
                g2.setColor(TEXT_WHITE);
                g2.drawString(s1, sx, dp(26));
                g2.setPaint(new GradientPaint(sx + fm.stringWidth(s1), dp(12), CYAN_BRIGHT, sx + w, dp(26), CYAN_MID));
                g2.drawString(s2, sx + fm.stringWidth(s1), dp(26));

                g2.setFont(FONT_TRACKING);
                g2.setColor(TEXT_MUTED);
                drawCenteredString(g2, "M E N U", cx - dp(45), dp(40), dp(90));
                g2.setColor(new Color(0, 185, 255, 120));
                g2.drawLine(cx - dp(54), dp(37), cx - dp(25), dp(37));
                g2.drawLine(cx + dp(25), dp(37), cx + dp(54), dp(37));
                g2.dispose();
            }
        };
        header.setOpaque(false);
        header.setPreferredSize(new Dimension(dp(270), dp(54)));
        header.setMaximumSize(new Dimension(Integer.MAX_VALUE, dp(54)));

        JPanel winBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, dp(4), dp(2)));
        winBtns.setOpaque(false);
        menuLangBtn = createTopBadgeButton("TH", dp(34), this::toggleLanguage);
        menuMinBtn = createTopBadgeButton("— หุบ", dp(48), () -> switchMode("PILL", PILL_SZ, PILL_SZ));
        winBtns.add(menuLangBtn);
        winBtns.add(menuMinBtn);
        header.add(winBtns, BorderLayout.EAST);
        panel.add(header);

        panel.add(Box.createVerticalStrut(dp(8)));

        // Row 1: ESP Toggle (46dp)
        AssetToggle espToggle = new AssetToggle(espEnabled, state -> espEnabled = state);
        espRow = new AssetMenuRow("ESP: ON/OFF (สลับ)", null, img("icon_esp"), false, espToggle::toggle);
        espRow.setRightComponent(espToggle);
        espRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, dp(46)));
        panel.add(espRow);
        panel.add(Box.createVerticalStrut(dp(7)));

        // Row 2: UNBAN BROWSER (48dp)
        menuUnbanRow = new AssetMenuRow("UNBAN BROWSER", "ล้างแคช/คุกกี้/ข้อมูลเว็บ", img("icon_trash"), true, () -> {});
        menuUnbanRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, dp(48)));
        panel.add(menuUnbanRow);
        panel.add(Box.createVerticalStrut(dp(7)));

        // Row 3: ออกจากเกม • กลับหน้าใส่คีย์ (44dp)
        logoutRow = new AssetMenuRow("ออกจากเกม • กลับหน้าใส่คีย์", null, img("icon_logout"), true, () -> {
            showConfirm = true;
            repaint();
        });
        logoutRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, dp(44)));
        panel.add(logoutRow);
        panel.add(Box.createVerticalStrut(dp(7)));

        // Row 4: ปิดแอป (44dp)
        exitRow = new AssetMenuRow("ปิดแอป", null, img("icon_power"), true, () -> System.exit(0));
        exitRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, dp(44)));
        panel.add(exitRow);

        panel.add(Box.createVerticalGlue());

        JLabel footer = new JLabel("—   POWERED BY GAME PANEL   —", SwingConstants.CENTER);
        footer.setFont(FONT_TRACKING);
        footer.setForeground(new Color(100, 165, 225));
        footer.setAlignmentX(Component.CENTER_ALIGNMENT);
        footer.setBorder(new EmptyBorder(dp(8), 0, dp(2), 0));
        panel.add(footer);

        return panel;
    }

    // ==================== FLOATING LOGO (48dp x 48dp, NO VFX) ====================

    private JPanel buildPillPanel() {
        return new JPanel(null) {
            private boolean hover = false;
            private Point pressScreen;
            private boolean dragged = false;
            {
                setOpaque(false);
                setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                addMouseListener(new MouseAdapter() {
                    @Override public void mouseEntered(MouseEvent e) { hover = true; repaint(); }
                    @Override public void mouseExited(MouseEvent e) { hover = false; repaint(); }
                    @Override public void mousePressed(MouseEvent e) {
                        pressScreen = e.getLocationOnScreen();
                        dragOffset = e.getPoint();
                        dragged = false;
                    }
                    @Override public void mouseReleased(MouseEvent e) {
                        if (!dragged) {
                            if ("MENU".equals(lastOpenCard)) switchMode("MENU", MENU_W, MENU_H);
                            else switchMode("LOGIN", LOGIN_W, LOGIN_H);
                        }
                    }
                });
                addMouseMotionListener(new MouseMotionAdapter() {
                    @Override public void mouseDragged(MouseEvent e) {
                        Point cur = e.getLocationOnScreen();
                        if (pressScreen != null && pressScreen.distance(cur) > 5) {
                            dragged = true;
                            setLocation(cur.x - dragOffset.x, cur.y - dragOffset.y);
                        }
                    }
                });
            }

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                enableAA(g2);
                int w = getWidth(), h = getHeight();
                BufferedImage emb = img("emblem_big");
                if (emb != null) {
                    int ew = hover ? dp(46) : dp(42);
                    int eh = (int) (ew * ((double) emb.getHeight() / emb.getWidth()));
                    g2.drawImage(emb, (w - ew) / 2, (h - eh) / 2, ew, eh, null);
                }
                g2.dispose();
            }
        };
    }

    private void switchMode(String card, int w, int h) {
        if (!"PILL".equals(card)) lastOpenCard = card;
        Point loc = getLocation();
        cardLayout.show(rootCards, card);
        setSize(w, h);
        setLocation(loc);
        revalidate();
        repaint();
    }

    // ==================== COMPONENTS ====================

    private class AssetFramePanel extends JPanel {
        AssetFramePanel() { setOpaque(false); }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            enableAA(g2);
            int w = getWidth(), h = getHeight();

            Shape bg = chamferRect(dp(8), dp(8), w - dp(16), h - dp(16), dp(16));
            g2.setPaint(new GradientPaint(0, 0, BG_PANEL_TOP, 0, h, BG_PANEL_BOT));
            g2.fill(bg);

            Shape oldClip = g2.getClip();
            g2.setClip(bg);

            float auraPulse = 0.75f + 0.25f * (float) Math.sin(timeSec * 2.0f);
            RadialGradientPaint aura = new RadialGradientPaint(
                    new Point2D.Float(w / 2f, dp(80)), dp(155),
                    new float[]{0f, 1f},
                    new Color[]{new Color(0, 195, 255, (int) (75 * auraPulse)), new Color(0, 185, 255, 0)}
            );
            g2.setPaint(aura);
            g2.fillRect(0, 0, w, h);

            BufferedImage spImg = img("vfx_sparkles");
            if (spImg != null) {
                int dy = (int) ((timeSec * 20f) % h);
                g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.30f));
                g2.drawImage(spImg, dp(14), h - dy, w - dp(28), dp(190), null);
                g2.drawImage(spImg, dp(14), -dy, w - dp(28), dp(190), null);
                g2.setComposite(AlphaComposite.SrcOver);
            }

            for (SparkParticle sp : sparks) {
                int px = (int) (sp.x * w);
                int py = (int) (sp.y * h);
                float twinkle = 0.5f + 0.5f * (float) Math.sin(timeSec * 4f + sp.phase);
                g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, sp.alpha * twinkle * 0.72f));
                g2.setColor(CYAN_BRIGHT);
                int s = (int) sp.size;
                g2.fillOval(px - s / 2, py - s / 2, s, s);
            }
            g2.setComposite(AlphaComposite.SrcOver);
            g2.setClip(oldClip);

            BufferedImage frameImg = img("frame_tall");
            if (frameImg != null) {
                int b = dp(34);
                drawNineSlice(g2, frameImg, 0, 0, w, h, b, b, b, b);
            } else {
                drawNeonBorder(g2, bg, CYAN_BRIGHT, 1.8f);
            }

            BufferedImage beam = img("vfx_beam_h");
            if (beam != null) {
                float sweep = (float) ((Math.sin(timeSec * 1.4f) + 1.0) * 0.5);
                int bw = dp(115);
                int bx = (int) (dp(14) + sweep * (w - bw - dp(28)));
                g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.85f));
                g2.drawImage(beam, bx, -dp(12), bw, dp(32), null);
                g2.drawImage(beam, w - bx - bw, h - dp(20), bw, dp(32), null);
            }

            BufferedImage star = img("vfx_star");
            if (star != null) {
                float a = 0.50f + 0.45f * (float) Math.sin(timeSec * 3.0f);
                g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, a));
                int st = dp(54);
                g2.drawImage(star, -dp(10), -dp(10), st, st, null);
                g2.drawImage(star, w - st + dp(10), h - st + dp(10), st, st, null);
            }

            BufferedImage arc = img("vfx_arc");
            if (arc != null) {
                float flash = (float) Math.pow(Math.max(0, Math.sin(timeSec * 2.3f)), 6);
                if (flash > 0.05f) {
                    g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, flash * 0.85f));
                    int as = dp(70);
                    g2.drawImage(arc, w - as, dp(14), as, as, null);
                }
            }

            g2.setComposite(AlphaComposite.SrcOver);
            g2.dispose();
        }
    }

    private class CyberEnterButton extends JPanel {
        private String label;
        private boolean hover = false;
        private boolean pressed = false;

        void setLabel(String l) { this.label = l; repaint(); }

        CyberEnterButton(String label, Runnable onClick) {
            this.label = label;
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { hover = true; repaint(); }
                @Override public void mouseExited(MouseEvent e) { hover = false; pressed = false; repaint(); }
                @Override public void mousePressed(MouseEvent e) { pressed = true; repaint(); }
                @Override public void mouseReleased(MouseEvent e) {
                    if (pressed && hover) onClick.run();
                    pressed = false;
                    repaint();
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            enableAA(g2);
            int w = getWidth(), h = getHeight();
            int off = pressed ? dp(1.5f) : 0;

            Shape glowS = chamferRect(dp(2), dp(2) + off, w - dp(4), h - dp(4), dp(12));
            g2.setColor(new Color(0, 215, 255, hover ? 95 : 50));
            g2.setStroke(new BasicStroke(4f));
            g2.draw(glowS);

            Shape s = chamferRect(dp(3), dp(3) + off, w - dp(6), h - dp(6), dp(11));
            Color top = hover ? new Color(55, 240, 255) : new Color(0, 205, 255);
            Color bot = hover ? new Color(0, 125, 250) : new Color(0, 88, 210);
            g2.setPaint(new GradientPaint(0, dp(3), top, 0, h - dp(3), bot));
            g2.fill(s);

            Shape oldClip = g2.getClip();
            g2.setClip(s);
            g2.setPaint(new GradientPaint(0, dp(3), new Color(255, 255, 255, 115), 0, h / 2, new Color(255, 255, 255, 0)));
            g2.fillRect(dp(3), dp(3) + off, w - dp(6), h / 2);
            g2.setClip(oldClip);

            drawNeonBorder(g2, s, new Color(195, 250, 255), 1.6f);

            g2.setFont(FONT_THAI_BOLD.deriveFont((float) dp(15)));
            FontMetrics fm = g2.getFontMetrics();
            int tw = fm.stringWidth(label);
            int startX = (w - (tw + dp(24))) / 2;
            int ry = h / 2 - dp(8) + off;

            g2.setColor(Color.WHITE);
            Path2D rocket = new Path2D.Float();
            rocket.moveTo(startX + dp(14), ry + dp(1));
            rocket.quadTo(startX + dp(14), ry + dp(11), startX + dp(5), ry + dp(11));
            rocket.lineTo(startX + dp(3), ry + dp(13));
            rocket.lineTo(startX + dp(5), ry + dp(5));
            rocket.quadTo(startX + dp(5), ry + dp(1), startX + dp(14), ry + dp(1));
            g2.fill(rocket);
            g2.setColor(new Color(0, 90, 200));
            g2.fillOval(startX + dp(8), ry + dp(5), dp(3), dp(3));

            int ty = (h + fm.getAscent()) / 2 - dp(2) + off;
            g2.setColor(new Color(0, 40, 110, 150));
            g2.drawString(label, startX + dp(23), ty + 1);
            g2.setColor(Color.WHITE);
            g2.drawString(label, startX + dp(22), ty);
            g2.dispose();
        }
    }

    private class AssetMenuRow extends JPanel {
        private String title;
        private String subtitle;
        private final BufferedImage icon;
        private final boolean showChevron;
        private boolean hover = false;

        void setTexts(String t, String s) { this.title = t; this.subtitle = s; repaint(); }

        AssetMenuRow(String title, String subtitle, BufferedImage icon, boolean showChevron, Runnable onClick) {
            this.title = title;
            this.subtitle = subtitle;
            this.icon = icon;
            this.showChevron = showChevron;
            setOpaque(false);
            setLayout(new BorderLayout());
            setBorder(new EmptyBorder(0, dp(10), 0, dp(10)));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { hover = true; repaint(); }
                @Override public void mouseExited(MouseEvent e) { hover = false; repaint(); }
                @Override public void mouseClicked(MouseEvent e) { onClick.run(); }
            });
        }

        void setRightComponent(JComponent comp) {
            JPanel wrap = new JPanel(new GridBagLayout());
            wrap.setOpaque(false);
            wrap.add(comp);
            add(wrap, BorderLayout.EAST);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            enableAA(g2);
            int w = getWidth(), h = getHeight();
            Shape s = chamferRect(1, 1, w - 2, h - 2, dp(8));

            g2.setColor(hover ? ROW_HOVER : ROW_BG);
            g2.fill(s);
            drawNeonBorder(g2, s, hover ? CYAN_BRIGHT : BORDER_DIM, hover ? 1.8f : 1.2f);

            if (icon != null) {
                int isz = dp(24);
                g2.drawImage(icon, dp(10), (h - isz) / 2, isz, isz, null);
            }

            int tx = dp(44);
            g2.setColor(TEXT_WHITE);
            g2.setFont(FONT_THAI_BOLD);
            if (subtitle == null) {
                FontMetrics fm = g2.getFontMetrics();
                g2.drawString(title, tx, (h + fm.getAscent()) / 2 - dp(2));
            } else {
                g2.drawString(title, tx, h / 2 - dp(2));
                g2.setColor(TEXT_MUTED);
                g2.setFont(FONT_THAI_SUB);
                g2.drawString(subtitle, tx, h / 2 + dp(12));
            }

            if (showChevron) {
                int cx = w - dp(16), cy = h / 2;
                g2.setColor(hover ? CYAN_BRIGHT : TEXT_MUTED);
                g2.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.drawLine(cx - dp(3), cy - dp(4), cx + dp(2), cy);
                g2.drawLine(cx + dp(2), cy, cx - dp(3), cy + dp(4));
            }

            g2.dispose();
        }
    }

    private class AssetToggle extends JComponent {
        private boolean on;
        private final java.util.function.Consumer<Boolean> listener;

        AssetToggle(boolean initial, java.util.function.Consumer<Boolean> listener) {
            this.on = initial;
            this.listener = listener;
            setPreferredSize(new Dimension(dp(48), dp(26)));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseClicked(MouseEvent e) { toggle(); }
            });
        }

        void toggle() {
            on = !on;
            listener.accept(on);
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            enableAA(g2);
            BufferedImage t = img(on ? "toggle_on" : "toggle_off");
            if (t != null) {
                g2.drawImage(t, 0, 0, getWidth(), getHeight(), null);
            }
            g2.dispose();
        }
    }

    private JButton createTopBadgeButton(String text, int width, Runnable onClick) {
        JButton btn = new JButton(text) {
            private boolean hover = false;
            {
                addMouseListener(new MouseAdapter() {
                    @Override public void mouseEntered(MouseEvent e) { hover = true; repaint(); }
                    @Override public void mouseExited(MouseEvent e) { hover = false; repaint(); }
                });
            }
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                enableAA(g2);
                int w = getWidth(), h = getHeight();
                Shape s = chamferRect(1, 1, w - 2, h - 2, dp(6));
                g2.setColor(hover ? new Color(0, 145, 235, 220) : new Color(10, 32, 72, 230));
                g2.fill(s);
                drawNeonBorder(g2, s, hover ? Color.WHITE : CYAN_BRIGHT, 1.3f);
                g2.setColor(Color.WHITE);
                g2.setFont(FONT_THAI_SUB.deriveFont(Font.BOLD, (float) dp(10.5f)));
                FontMetrics fm = g2.getFontMetrics();
                int tx = (w - fm.stringWidth(getText())) / 2;
                int ty = (h + fm.getAscent()) / 2 - dp(1.5f);
                g2.drawString(getText(), tx, ty);
                g2.dispose();
            }
        };
        btn.setContentAreaFilled(false);
        btn.setBorderPainted(false);
        btn.setFocusPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.setPreferredSize(new Dimension(width, dp(22)));
        btn.addActionListener(e -> onClick.run());
        return btn;
    }

    // ==================== HELPERS ====================

    private static void drawRotated(Graphics2D g2, BufferedImage img, int cx, int cy, int w, int h, float angleRad, float alpha) {
        Graphics2D g = (Graphics2D) g2.create();
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
        g.translate(cx, cy);
        g.rotate(angleRad);
        g.drawImage(img, -w / 2, -h / 2, w, h, null);
        g.dispose();
    }

    private static void drawNineSlice(Graphics2D g2, BufferedImage src, int dx, int dy, int dw, int dh,
                                      int left, int top, int right, int bottom) {
        int sw = src.getWidth(), sh = src.getHeight();
        g2.drawImage(src, dx, dy, dx + left, dy + top, 0, 0, left, top, null);
        g2.drawImage(src, dx + dw - right, dy, dx + dw, dy + top, sw - right, 0, sw, top, null);
        g2.drawImage(src, dx, dy + dh - bottom, dx + left, dy + dh, 0, sh - bottom, left, sh, null);
        g2.drawImage(src, dx + dw - right, dy + dh - bottom, dx + dw, dy + dh, sw - right, sh - bottom, sw, sh, null);
        g2.drawImage(src, dx + left, dy, dx + dw - right, dy + top, left, 0, sw - right, top, null);
        g2.drawImage(src, dx + left, dy + dh - bottom, dx + dw - right, dy + dh, left, sh - bottom, sw - right, sh, null);
        g2.drawImage(src, dx, dy + top, dx + left, dy + dh - bottom, 0, top, left, sh - bottom, null);
        g2.drawImage(src, dx + dw - right, dy + top, dx + dw, dy + dh - bottom, sw - right, top, sw, sh - bottom, null);
        g2.drawImage(src, dx + left, dy + top, dx + dw - right, dy + dh - bottom, left, top, sw - right, sh - bottom, null);
    }

    private void setupPlaceholder(JTextField field, String placeholder) {
        field.setText(placeholder);
        field.setForeground(TEXT_MUTED);
        field.addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent e) {
                String ph = t("ใส่คีย์ของคุณที่นี่...", "Enter your key here...");
                if (field.getText().equals(ph)) {
                    field.setText("");
                    field.setForeground(TEXT_WHITE);
                }
            }
            @Override public void focusLost(FocusEvent e) {
                if (field.getText().trim().isEmpty()) {
                    field.setText(t("ใส่คีย์ของคุณที่นี่...", "Enter your key here..."));
                    field.setForeground(TEXT_MUTED);
                }
            }
        });
    }

    private static Shape chamferRect(int x, int y, int w, int h, int c) {
        Path2D p = new Path2D.Float();
        p.moveTo(x + c, y);
        p.lineTo(x + w - c, y);
        p.lineTo(x + w, y + c);
        p.lineTo(x + w, y + h - c);
        p.lineTo(x + w - c, y + h);
        p.lineTo(x + c, y + h);
        p.lineTo(x, y + h - c);
        p.lineTo(x, y + c);
        p.closePath();
        return p;
    }

    private static void drawNeonBorder(Graphics2D g2, Shape s, Color c, float stroke) {
        g2.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), 70));
        g2.setStroke(new BasicStroke(stroke + 2.0f));
        g2.draw(s);
        g2.setColor(c);
        g2.setStroke(new BasicStroke(stroke));
        g2.draw(s);
    }

    private static void drawCenteredString(Graphics2D g2, String text, int x, int y, int width) {
        FontMetrics fm = g2.getFontMetrics();
        g2.drawString(text, x + (width - fm.stringWidth(text)) / 2, y);
    }

    private static void enableAA(Graphics2D g2) {
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
    }

    private static Font pickThaiFont(int style, int size) {
        String[] candidates = {"Leelawadee UI", "Tahoma", "Segoe UI", "SansSerif"};
        for (String name : candidates) {
            Font f = new Font(name, style, size);
            if (f.canDisplay('ก')) return f;
        }
        return new Font("SansSerif", style, size);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new GamePanelUI().setVisible(true));
    }
}
