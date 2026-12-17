import static swing.SwingUi.*;
import javax.swing.*;
import javax.swing.border.*;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.util.*;
import java.util.List;

/**
 * GYMSYNC - Gym Membership & Workout Plan Management System
 * Desktop Application (Java Swing + JDBC)
 *
 * Team (DIT 2-3 Group 3):
 *   - Musnit, Jhan Vince Aaron (Project Manager / DB Schema & Exercise Data)
 *   - Teston, Christian        (Developer / Java Classes, JDBC, CRUD & Logic)
 *   - Barizo, MikeAndrew       (QA Tester / Verification, Validation & Reports)
 *   - Texon, Broderick         (UI/UX Designer)
 */
@SuppressWarnings("serial")
public final class gymsyncapp extends JFrame {
    private static final long serialVersionUID = 1L;

    private final DataRepository repo;
    private final CardLayout rootCardLayout = new CardLayout();
    private final JPanel rootContainer = new JPanel(rootCardLayout);
    private User currentUser;

    // Window title, database, errors
    public gymsyncapp() {
        super("GymSync - Fitness & Membership App");
        this.repo = new DataRepository();
        this.repo.initializeDatabase();
        Thread.currentThread().setUncaughtExceptionHandler((thread, error) -> {
            error.printStackTrace();
            JOptionPane.showMessageDialog(this, error instanceof UncheckedIOException
                    ? "Save failed. Check disk space and permissions. Reopen GymSync before continuing."
                    : "Operation failed. See the application log.", "GymSync", JOptionPane.ERROR_MESSAGE);
            if (error instanceof UncheckedIOException) System.exit(1);
        });

        // Window behavior, dimensions, screen placement, and background
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1280, 820);
        setMinimumSize(new Dimension(1080, 720));
        setLocationRelativeTo(null);
        getContentPane().setBackground(BG_OBSIDIAN);

        showLoginScreen();
        setContentPane(rootContainer);
    }

    private void toggleTheme() {
        installLookAndFeel(!darkMode);
        SwingUtilities.updateComponentTreeUI(this);
        getContentPane().setBackground(BG_OBSIDIAN);
        if (currentUser != null) {
            routeToRoleDashboard(currentUser);
        } else {
            showLoginScreen();
        }
    }

    // Login and main shell

    private void showLoginScreen() {
        currentUser = null;
        rootContainer.removeAll();
        rootContainer.add(buildLoginPanel(), "LOGIN");
        rootCardLayout.show(rootContainer, "LOGIN");
        rootContainer.revalidate();
        rootContainer.repaint();
    }

    private void routeToRoleDashboard(User user) {
        boolean admin = "Admin".equalsIgnoreCase(user.role);
        if (!admin && !"Staff".equalsIgnoreCase(user.role)) {
            JOptionPane.showMessageDialog(this,
                    "Desk Management Access Only.\nMember accounts are managed by Front Desk Staff - please sign in as Admin or Staff.",
                    "Operator Access Required", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        currentUser = user;
        rootContainer.removeAll();
        rootContainer.add(buildDashboard(admin), "DASHBOARD");
        rootCardLayout.show(rootContainer, "DASHBOARD");
        rootContainer.revalidate();
        rootContainer.repaint();
    }

    private JPanel buildLoginPanel() {
        JPanel split = new JPanel(new GridLayout(1, 2));
        split.setBackground(BG_OBSIDIAN);

        // Left showcase panel
        JPanel leftHero = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setColor(new Color(15, 23, 42));
                g2.fillRect(0, 0, getWidth(), getHeight());
                g2.setColor(new Color(30, 41, 59));
                g2.drawLine(0, getHeight() - 120, getWidth(), getHeight() - 220);
                g2.drawLine(0, getHeight() - 80, getWidth(), getHeight() - 180);
                g2.dispose();
            }
        };
        leftHero.setBorder(new EmptyBorder(48, 52, 42, 52));

        JPanel brandHeader = transparentPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        JLabel markLbl = new JLabel(new VectorIcon(VectorIcon.Kind.DUMBBELL, 22, new Color(16, 185, 129)));
        JLabel brandName = new JLabel("GYMSYNC");
        brandName.setFont(new Font("SansSerif", Font.BOLD, 20));
        brandName.setForeground(Color.WHITE);
        brandHeader.add(markLbl);
        brandHeader.add(brandName);

        JPanel heroCopy = new JPanel();
        heroCopy.setOpaque(false);
        heroCopy.setLayout(new BoxLayout(heroCopy, BoxLayout.Y_AXIS));
        heroCopy.setBorder(new EmptyBorder(64, 0, 0, 0));

        JLabel headline = new JLabel("<html>Front Desk &amp; Gym<br>Operations Console</html>");
        headline.setFont(new Font("SansSerif", Font.BOLD, 34));
        headline.setForeground(Color.WHITE);
        headline.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel lead = new JLabel("<html>Manage member passes, 1-month renewals, expiry alerts, and equipment-aware workout plans from one unified desk console.</html>");
        lead.setFont(new Font("SansSerif", Font.PLAIN, 14));
        lead.setForeground(new Color(148, 163, 184));
        lead.setAlignmentX(Component.LEFT_ALIGNMENT);

        heroCopy.add(headline);
        heroCopy.add(Box.createVerticalStrut(14));
        heroCopy.add(lead);
        heroCopy.add(Box.createVerticalStrut(32));
        heroCopy.add(makeHeroBullet("Instant Active / Expired pass check at front desk"));
        heroCopy.add(Box.createVerticalStrut(12));
        heroCopy.add(makeHeroBullet("Automated 1-month renewal date calculations"));
        heroCopy.add(Box.createVerticalStrut(12));
        heroCopy.add(makeHeroBullet("Rule-based & custom workout planning with muscle map"));

        JLabel heroFoot = new JLabel("DIT 2-3 Group 3  •  Java Swing + MySQL Case Study");
        heroFoot.setFont(new Font("SansSerif", Font.PLAIN, 12));
        heroFoot.setForeground(new Color(100, 116, 139));

        leftHero.add(brandHeader, BorderLayout.NORTH);
        leftHero.add(heroCopy, BorderLayout.CENTER);
        leftHero.add(heroFoot, BorderLayout.SOUTH);

        // Right sign-in panel
        JPanel rightWrap = new JPanel(new GridBagLayout());
        rightWrap.setBackground(BG_SURFACE);

        JPanel formBox = new JPanel();
        formBox.setOpaque(false);
        formBox.setLayout(new BoxLayout(formBox, BoxLayout.Y_AXIS));
        formBox.setPreferredSize(new Dimension(380, 440));

        JPanel topControls = transparentPanel(new BorderLayout());
        topControls.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
        JLabel roleChip = label("OPERATOR SIGN IN", Font.BOLD, 11, NEON_EMERALD);
        JButton btnTheme = createSecondaryButton(darkMode ? "Light Mode" : "Dark Mode",
                darkMode ? VectorIcon.Kind.SUN : VectorIcon.Kind.MOON, TEXT_SECONDARY);
        btnTheme.addActionListener(e -> toggleTheme());
        topControls.add(roleChip, BorderLayout.WEST);
        topControls.add(btnTheme, BorderLayout.EAST);

        JLabel signInTitle = label("Welcome back", Font.BOLD, 26, TEXT_PRIMARY);
        signInTitle.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel signInSub = label("Sign in with your Admin or Front Desk Staff account.", Font.PLAIN, 13, TEXT_MUTED);
        signInSub.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel userLbl = label("Username", Font.BOLD, 12, TEXT_PRIMARY);
        userLbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        JTextField userField = createStyledTextField("");
        userField.putClientProperty("JTextField.placeholderText", "e.g. admin or staff");
        userField.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
        userField.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel passLbl = label("Password", Font.BOLD, 12, TEXT_PRIMARY);
        passLbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        JPasswordField passField = createStyledPasswordField();
        passField.putClientProperty("JTextField.placeholderText", "Enter password");
        passField.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
        passField.setAlignmentX(Component.LEFT_ALIGNMENT);

        JButton loginBtn = createPrimaryButton("Sign in to Console", null);
        loginBtn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        loginBtn.setAlignmentX(Component.LEFT_ALIGNMENT);

        ActionListener doLogin = e -> {
            String u = userField.getText().trim();
            String p = new String(passField.getPassword());
            if (u.isEmpty() || p.isEmpty()) {
                JOptionPane.showMessageDialog(this, "Please enter both username and password.",
                        "Missing Credentials", JOptionPane.WARNING_MESSAGE);
                return;
            }
            User auth = repo.authenticate(u, p);
            if (auth == null) {
                JOptionPane.showMessageDialog(this, "Invalid username or password.",
                        "Sign-In Failed", JOptionPane.ERROR_MESSAGE);
                return;
            }
            routeToRoleDashboard(auth);
        };
        loginBtn.addActionListener(doLogin);
        passField.addActionListener(doLogin);

        JLabel quickLbl = label("QUICK DEMO OPERATOR ACCESS", Font.BOLD, 10, TEXT_MUTED);
        quickLbl.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel demoBtns = transparentPanel(new GridLayout(1, 2, 10, 0));
        demoBtns.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
        demoBtns.setAlignmentX(Component.LEFT_ALIGNMENT);

        JButton btnAdminDemo = createSecondaryButton("Admin Console", VectorIcon.Kind.SHIELD, TEXT_SECONDARY);
        JButton btnStaffDemo = createSecondaryButton("Front Desk Staff", VectorIcon.Kind.USERS, NEON_EMERALD);
        btnAdminDemo.addActionListener(e -> { userField.setText("admin"); passField.setText("admin123"); doLogin.actionPerformed(null); });
        btnStaffDemo.addActionListener(e -> { userField.setText("staff"); passField.setText("staff123"); doLogin.actionPerformed(null); });
        demoBtns.add(btnAdminDemo);
        demoBtns.add(btnStaffDemo);

        formBox.add(topControls);
        formBox.add(Box.createVerticalStrut(18));
        formBox.add(signInTitle);
        formBox.add(Box.createVerticalStrut(4));
        formBox.add(signInSub);
        formBox.add(Box.createVerticalStrut(24));
        formBox.add(userLbl);
        formBox.add(Box.createVerticalStrut(6));
        formBox.add(userField);
        formBox.add(Box.createVerticalStrut(14));
        formBox.add(passLbl);
        formBox.add(Box.createVerticalStrut(6));
        formBox.add(passField);
        formBox.add(Box.createVerticalStrut(20));
        formBox.add(loginBtn);
        formBox.add(Box.createVerticalStrut(24));
        if (repo.isDemo()) {
            formBox.add(quickLbl);
            formBox.add(Box.createVerticalStrut(8));
            formBox.add(demoBtns);
        }

        rightWrap.add(formBox);

        split.add(leftHero);
        split.add(rightWrap);
        return split;
    }

    private JPanel makeHeroBullet(String text) {
        JPanel p = transparentPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, 26));
        JLabel ico = new JLabel(new VectorIcon(VectorIcon.Kind.CHECK, 15, new Color(16, 185, 129)));
        JLabel lbl = new JLabel(text);
        lbl.setFont(new Font("SansSerif", Font.PLAIN, 13));
        lbl.setForeground(new Color(226, 232, 240));
        p.add(ico);
        p.add(lbl);
        return p;
    }

    private JPanel buildAppShell(String consoleSubtitle, LinkedHashMap<String, JPanel> navScreens) {
        JPanel shell = new JPanel(new BorderLayout());
        shell.setBackground(BG_OBSIDIAN);

        CardLayout contentLayout = new CardLayout();
        JPanel contentArea = transparentPanel(contentLayout);

        JPanel sidebar = new JPanel(new BorderLayout());
        sidebar.setBackground(BG_SURFACE);
        sidebar.setPreferredSize(new Dimension(232, 0));
        sidebar.setBorder(new MatteBorder(0, 0, 0, 1, BORDER_SUBTLE));

        // Sidebar Brand Header
        JPanel brandPanel = transparentPanel(new BorderLayout(0, 4));
        brandPanel.setBorder(new CompoundBorder(
                new MatteBorder(0, 0, 1, 0, BORDER_SUBTLE),
                new EmptyBorder(16, 18, 14, 18)
        ));
        JPanel logoRow = transparentPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        JLabel logoIcon = new JLabel(new VectorIcon(VectorIcon.Kind.DUMBBELL, 18, NEON_EMERALD));
        JLabel logoTitle = label("GYMSYNC", Font.BOLD, 16, TEXT_PRIMARY);
        logoRow.add(logoIcon);
        logoRow.add(logoTitle);

        JLabel subTitleLbl = label(consoleSubtitle, Font.PLAIN, 11, TEXT_MUTED);
        subTitleLbl.setBorder(new EmptyBorder(2, 2, 0, 0));
        brandPanel.add(logoRow, BorderLayout.NORTH);
        brandPanel.add(subTitleLbl, BorderLayout.SOUTH);

        // Sidebar Nav List
        JPanel navWrap = transparentPanel(new BorderLayout());
        navWrap.setBorder(new EmptyBorder(14, 12, 14, 12));
        JLabel navHdr = label("OPERATIONS", Font.BOLD, 10, TEXT_MUTED);
        navHdr.setBorder(new EmptyBorder(0, 10, 8, 10));

        JPanel navList = new JPanel();
        navList.setOpaque(false);
        navList.setLayout(new BoxLayout(navList, BoxLayout.Y_AXIS));

        String initialTitle = navScreens.isEmpty() ? consoleSubtitle : navScreens.keySet().iterator().next();
        JLabel pageTitleLbl = label(initialTitle, Font.BOLD, 18, TEXT_PRIMARY);

        List<JButton> navButtons = new ArrayList<>();
        int idx = 0;
        for (Map.Entry<String, JPanel> entry : navScreens.entrySet()) {
            String key = entry.getKey();
            contentArea.add(entry.getValue(), key);
            final int tabIdx = idx;
            JButton navBtn = new JButton(key);
            navBtn.putClientProperty("active", idx == 0);
            navBtn.setIcon(new VectorIcon(VectorIcon.forTab(key), 15, idx == 0 ? NEON_EMERALD : TEXT_MUTED));
            navBtn.setIconTextGap(10);
            navBtn.setHorizontalAlignment(SwingConstants.LEFT);
            navBtn.setFont(new Font("SansSerif", idx == 0 ? Font.BOLD : Font.PLAIN, 13));
            navBtn.setFocusPainted(false);
            navBtn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
            navBtn.setAlignmentX(Component.LEFT_ALIGNMENT);
            navBtn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            applyNavBtnStyle(navBtn, idx == 0);

            navBtn.addActionListener(e -> {
                for (int i = 0; i < navButtons.size(); i++) {
                    JButton b = navButtons.get(i);
                    boolean isThis = (i == tabIdx);
                    b.putClientProperty("active", isThis);
                    b.setFont(new Font("SansSerif", isThis ? Font.BOLD : Font.PLAIN, 13));
                    b.setIcon(new VectorIcon(VectorIcon.forTab(b.getText()), 15, isThis ? NEON_EMERALD : TEXT_MUTED));
                    applyNavBtnStyle(b, isThis);
                }
                pageTitleLbl.setText(key);
                Object onTabSelected = entry.getValue().getClientProperty("onTabSelected");
                if (onTabSelected instanceof Runnable) {
                    ((Runnable) onTabSelected).run();
                }
                contentLayout.show(contentArea, key);
            });

            navButtons.add(navBtn);
            navList.add(navBtn);
            navList.add(Box.createVerticalStrut(4));
            idx++;
        }
        navWrap.add(navHdr, BorderLayout.NORTH);
        navWrap.add(navList, BorderLayout.CENTER);

        // Sidebar Footer: Theme Toggle + User + Sign Out
        JPanel footer = new JPanel();
        footer.setOpaque(false);
        footer.setLayout(new BoxLayout(footer, BoxLayout.Y_AXIS));
        footer.setBorder(new CompoundBorder(
                new MatteBorder(1, 0, 0, 0, BORDER_SUBTLE),
                new EmptyBorder(12, 14, 14, 14)
        ));

        JLabel userNameLbl = label(currentUser.getFullName(), Font.BOLD, 13, TEXT_PRIMARY);
        userNameLbl.setAlignmentX(Component.LEFT_ALIGNMENT);

        String dbTag = repo.getStorageModeLabel();
        JLabel userRoleLbl = new JLabel(currentUser.role.toUpperCase(Locale.ROOT) + "  •  " + dbTag);
        userRoleLbl.setFont(new Font("SansSerif", Font.PLAIN, 11));
        userRoleLbl.setForeground(repo.isPersistent() ? NEON_EMERALD : TEXT_MUTED);
        userRoleLbl.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel footerBtns = transparentPanel(new GridLayout(1, 2, 6, 0));
        footerBtns.setAlignmentX(Component.LEFT_ALIGNMENT);
        footerBtns.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));

        JButton btnTheme = createSecondaryButton(darkMode ? "Light" : "Dark",
                darkMode ? VectorIcon.Kind.SUN : VectorIcon.Kind.MOON, TEXT_SECONDARY);
        btnTheme.addActionListener(e -> toggleTheme());
        JButton btnLogout = createSecondaryButton("Sign Out", VectorIcon.Kind.LOGOUT, TEXT_SECONDARY);
        btnLogout.addActionListener(e -> showLoginScreen());

        footerBtns.add(btnTheme);
        footerBtns.add(btnLogout);

        footer.add(userNameLbl);
        footer.add(Box.createVerticalStrut(2));
        footer.add(userRoleLbl);
        footer.add(Box.createVerticalStrut(10));
        footer.add(footerBtns);

        sidebar.add(brandPanel, BorderLayout.NORTH);
        sidebar.add(navWrap, BorderLayout.CENTER);
        sidebar.add(footer, BorderLayout.SOUTH);

        // Main Workspace
        JPanel workspace = new JPanel(new BorderLayout());
        workspace.setBackground(BG_OBSIDIAN);

        JPanel pageHeader = new JPanel(new BorderLayout());
        pageHeader.setBackground(BG_SURFACE);
        pageHeader.setBorder(new CompoundBorder(
                new MatteBorder(0, 0, 1, 0, BORDER_SUBTLE),
                new EmptyBorder(14, 22, 14, 22)
        ));
        pageHeader.add(pageTitleLbl, BorderLayout.WEST);

        JLabel dbPill = new JLabel(dbTag);
        dbPill.setFont(new Font("SansSerif", Font.BOLD, 11));
        dbPill.setForeground(repo.isPersistent() ? NEON_EMERALD : TEXT_MUTED);
        pageHeader.add(dbPill, BorderLayout.EAST);

        workspace.add(pageHeader, BorderLayout.NORTH);
        workspace.add(contentArea, BorderLayout.CENTER);

        shell.add(sidebar, BorderLayout.WEST);
        shell.add(workspace, BorderLayout.CENTER);
        return shell;
    }

    private void applyNavBtnStyle(JButton b, boolean active) {
        if (active) {
            Color activeBg = darkMode ? new Color(16, 185, 129, 28) : new Color(236, 253, 245);
            b.setForeground(darkMode ? TEXT_PRIMARY : new Color(6, 95, 70));
            b.putClientProperty("FlatLaf.style",
                    "background: " + hex(activeBg) + "; foreground: " + hex(b.getForeground()) + "; " +
                    "borderWidth: 0; arc: 8; margin: 8,12,8,12");
        } else {
            b.setForeground(TEXT_SECONDARY);
            b.putClientProperty("FlatLaf.style",
                    "background: " + hex(BG_SURFACE) + "; foreground: " + hex(TEXT_SECONDARY) + "; " +
                    "hoverBackground: " + hex(CARD_HIGHLIGHT) + "; borderWidth: 0; arc: 8; margin: 8,12,8,12");
        }
    }

    private JPanel buildDashboard(boolean admin) {
        var desk = new FrontDeskTabs(this, repo);
        var workouts = new WorkoutTabs(this, repo);
        var screens = new LinkedHashMap<String, JPanel>();
        screens.put(admin ? "Member Check-In & Renewals" : "Member Check-In", desk.buildFrontDeskMemberTab(admin));
        screens.put("Walk-In Guests", desk.buildWalkInTab(admin));
        if (admin) {
            var management = new AdminTabs(this, repo);
            screens.put("Analytics & Reports", management.buildReportsTab());
            screens.put("Exercise Library", workouts.buildExerciseLibraryTab());
            screens.put("Workout Coach", workouts.buildStaffWorkoutHelperTab());
            screens.put("Staff Accounts", management.buildAdminUserManagementTab(currentUser));
            screens.put("Expiry Alerts", desk.buildAlertListTab());
        } else {
            screens.put("Expiry Alerts", desk.buildAlertListTab());
            screens.put("Workout Coach", workouts.buildStaffWorkoutHelperTab());
        }
        return buildAppShell(admin ? "Administrator Console" : "Front Desk Operator", screens);
    }

    public static void main(String[] args) throws Exception {
        boolean useSwing = "swing".equalsIgnoreCase(System.getProperty("gymsync.ui", ""));
        if (!useSwing && args != null) {
            for (String arg : args) {
                if ("--swing".equalsIgnoreCase(arg) || "-swing".equalsIgnoreCase(arg)) {
                    useSwing = true;
                    break;
                }
            }
        }
        if (useSwing) {
            installLookAndFeel(false);
            SwingUtilities.invokeLater(() -> {
                gymsyncapp app = new gymsyncapp();
                app.setVisible(true);
            });
            return;
        }
        GymsyncServer.main(args);
    }
}
