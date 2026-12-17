import static swing.SwingUi.*;
import javax.swing.*;
import javax.swing.border.*;
import java.awt.*;
import java.time.LocalDate;

@SuppressWarnings("serial")
final class MemberInspectorPanel extends JPanel {
    private final JPanel avatarCircle;
    private final JLabel lblInitials = new JLabel("--", SwingConstants.CENTER);
    private final JLabel lblName = new JLabel("Select a Member");
    private final JLabel lblMeta = new JLabel("Click any row to inspect");
    private final JLabel lblStatusPill = new JLabel("NO SELECTION", SwingConstants.CENTER);
    private final JLabel lblCycleDays = new JLabel("--");
    private final JProgressBar cycleBar = new JProgressBar(0, 30);

    private final JLabel valLevel = new JLabel("-");
    private final JLabel valGender = new JLabel("-");
    private final JLabel valContact = new JLabel("-");
    private final JLabel valEmergency = new JLabel("-");
    private final JLabel valPeriod = new JLabel("-");
    private final JLabel valNextRenewal = new JLabel("-");

    private final JButton btnRenew;
    private final JButton btnEdit;
    private final JButton btnDelete;
    private User activeMember;

    MemberInspectorPanel(boolean allowDelete, java.util.function.Consumer<User> onRenew,
                         java.util.function.Consumer<User> onEdit, java.util.function.Consumer<User> onDelete) {
        setLayout(new BorderLayout(0, 14));
        setBackground(CARD_SURFACE);
        setBorder(new EmptyBorder(18, 18, 18, 18));
        setPreferredSize(new Dimension(340, 0));
        putClientProperty("FlatLaf.style",
                "background: " + hex(CARD_SURFACE) + "; border: 1,1,1,1," + hex(BORDER_SUBTLE) + ",1,10");

        // Header: Avatar + Name + Status
        JPanel header = transparentPanel(new BorderLayout(12, 8));

        avatarCircle = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(getBackground());
                g2.fillOval(0, 0, getWidth(), getHeight());
                g2.dispose();
            }
        };
        avatarCircle.setOpaque(false);
        avatarCircle.setPreferredSize(new Dimension(46, 46));
        avatarCircle.setBackground(CARD_HIGHLIGHT);
        lblInitials.setFont(new Font("SansSerif", Font.BOLD, 16));
        lblInitials.setForeground(TEXT_PRIMARY);
        avatarCircle.add(lblInitials, BorderLayout.CENTER);

        JPanel nameStack = transparentPanel(new GridLayout(2, 1, 0, 2));
        lblName.setFont(new Font("SansSerif", Font.BOLD, 16));
        lblName.setForeground(TEXT_PRIMARY);
        lblMeta.setFont(new Font("SansSerif", Font.PLAIN, 12));
        lblMeta.setForeground(TEXT_MUTED);
        nameStack.add(lblName);
        nameStack.add(lblMeta);

        JPanel topIdentity = transparentPanel(new BorderLayout(12, 0));
        topIdentity.add(avatarCircle, BorderLayout.WEST);
        topIdentity.add(nameStack, BorderLayout.CENTER);

        lblStatusPill.setFont(new Font("SansSerif", Font.BOLD, 11));
        lblStatusPill.setOpaque(true);
        lblStatusPill.setBorder(new EmptyBorder(5, 10, 5, 10));

        header.add(topIdentity, BorderLayout.NORTH);
        header.add(lblStatusPill, BorderLayout.SOUTH);

        // Body: cycle progress and details
        JPanel body = new JPanel();
        body.setOpaque(false);
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));

        JPanel cycleHead = transparentPanel(new BorderLayout());
        cycleHead.setMaximumSize(new Dimension(Integer.MAX_VALUE, 20));
        JLabel lblCycleTitle = label("MEMBERSHIP CYCLE", Font.BOLD, 10, TEXT_MUTED);
        lblCycleDays.setFont(new Font("SansSerif", Font.BOLD, 11));
        cycleHead.add(lblCycleTitle, BorderLayout.WEST);
        cycleHead.add(lblCycleDays, BorderLayout.EAST);

        cycleBar.setStringPainted(false);
        cycleBar.setPreferredSize(new Dimension(0, 8));
        cycleBar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 8));

        body.add(cycleHead);
        body.add(Box.createVerticalStrut(6));
        body.add(cycleBar);
        body.add(Box.createVerticalStrut(14));
        body.add(makeTwoColMeta("FITNESS LEVEL", valLevel, "GENDER", valGender));
        body.add(makeDivider());
        body.add(makeSingleMeta("CONTACT & ADDRESS", valContact));
        body.add(makeDivider());
        body.add(makeSingleMeta("EMERGENCY CONTACT", valEmergency));
        body.add(makeDivider());
        body.add(makeSingleMeta("CURRENT 1-MONTH PERIOD", valPeriod));
        body.add(makeDivider());
        body.add(makeSingleMeta("NEXT RENEWAL WINDOW", valNextRenewal));

        // Embedded Quick Actions Footer
        JPanel footer = transparentPanel(new GridLayout(allowDelete ? 2 : 1, 1, 0, 8));
        JPanel primaryRow = transparentPanel(new GridLayout(1, 2, 8, 0));

        btnRenew = createPrimaryButton("Renew +1 Mo", VectorIcon.Kind.REFRESH);
        btnEdit = createSecondaryButton("Edit Profile", VectorIcon.Kind.EDIT, TEXT_SECONDARY);
        btnDelete = createDangerButton("Delete Member", VectorIcon.Kind.TRASH);

        btnRenew.addActionListener(e -> { if (activeMember != null) onRenew.accept(activeMember); });
        btnEdit.addActionListener(e -> { if (activeMember != null) onEdit.accept(activeMember); });
        btnDelete.addActionListener(e -> { if (activeMember != null) onDelete.accept(activeMember); });

        primaryRow.add(btnRenew);
        primaryRow.add(btnEdit);
        footer.add(primaryRow);
        if (allowDelete) {
            footer.add(btnDelete);
        }

        add(header, BorderLayout.NORTH);
        add(body, BorderLayout.CENTER);
        add(footer, BorderLayout.SOUTH);
        setMemberData(null, null);
    }

    private JPanel makeDivider() {
        JPanel d = new JPanel();
        d.setBackground(BORDER_SUBTLE);
        d.setMaximumSize(new Dimension(Integer.MAX_VALUE, 1));
        d.setPreferredSize(new Dimension(0, 1));
        JPanel wrap = transparentPanel(new BorderLayout());
        wrap.setBorder(new EmptyBorder(8, 0, 8, 0));
        wrap.setMaximumSize(new Dimension(Integer.MAX_VALUE, 17));
        wrap.add(d, BorderLayout.CENTER);
        return wrap;
    }

    private JPanel makeSingleMeta(String title, JLabel val) {
        JPanel p = transparentPanel(new BorderLayout(0, 2));
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
        JLabel t = label(title, Font.BOLD, 10, TEXT_MUTED);
        val.setFont(new Font("SansSerif", Font.PLAIN, 13));
        val.setForeground(TEXT_PRIMARY);
        p.add(t, BorderLayout.NORTH);
        p.add(val, BorderLayout.CENTER);
        return p;
    }

    private JPanel makeTwoColMeta(String t1, JLabel v1, String t2, JLabel v2) {
        JPanel row = transparentPanel(new GridLayout(1, 2, 12, 0));
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
        row.add(makeSingleMeta(t1, v1));
        row.add(makeSingleMeta(t2, v2));
        return row;
    }

    void setMemberData(User member, Membership latest) {
        this.activeMember = member;
        boolean hasMember = member != null;
        btnRenew.setEnabled(hasMember);
        btnEdit.setEnabled(hasMember);
        btnDelete.setEnabled(hasMember);

        if (!hasMember) {
            lblInitials.setText("--");
            avatarCircle.setBackground(CARD_HIGHLIGHT);
            lblName.setText("No Member Selected");
            lblMeta.setText("Select a row in the directory");
            lblStatusPill.setText("READY");
            lblStatusPill.setBackground(CARD_HIGHLIGHT);
            lblStatusPill.setForeground(TEXT_MUTED);
            lblCycleDays.setText("--");
            lblCycleDays.setForeground(TEXT_MUTED);
            cycleBar.setValue(0);
            valLevel.setText("-");
            valGender.setText("-");
            valContact.setText("-");
            valEmergency.setText("-");
            valPeriod.setText("-");
            valNextRenewal.setText("-");
            return;
        }

        LocalDate today = LocalDate.now();
        String status = latest != null ? latest.getComputedStatus(today) : "Expired";
        boolean isActive = "Active".equalsIgnoreCase(status);
        long daysLeft = latest != null ? latest.getDaysRemaining(today) : -999;

        lblInitials.setText(member.getInitials());
        lblInitials.setForeground(isActive ? NEON_EMERALD : CORAL_RED);
        avatarCircle.setBackground(isActive
                ? (darkMode ? new Color(16, 185, 129, 40) : new Color(236, 253, 245))
                : (darkMode ? new Color(244, 63, 94, 40) : new Color(255, 241, 242)));
        lblName.setText(member.getFullName());
        lblMeta.setText("@" + member.username + "  •  Member #" + member.userId);

        lblStatusPill.setText(isActive ? "ACTIVE PASS - ENTRY CLEARED" : "EXPIRED PASS - RENEWAL NEEDED");
        lblStatusPill.setForeground(isActive ? NEON_EMERALD : CORAL_RED);
        lblStatusPill.setBackground(isActive
                ? (darkMode ? new Color(16, 185, 129, 32) : new Color(236, 253, 245))
                : (darkMode ? new Color(244, 63, 94, 32) : new Color(255, 241, 242)));

        lblCycleDays.setText(latest != null
                ? (daysLeft >= 0 ? daysLeft + " of 30 days left" : Math.abs(daysLeft) + " days overdue")
                : "No Record");
        lblCycleDays.setForeground(isActive ? NEON_EMERALD : CORAL_RED);
        cycleBar.setValue(isActive ? (int) Math.max(2, Math.min(30, daysLeft)) : 30);
        cycleBar.setForeground(isActive ? NEON_EMERALD : CORAL_RED);

        valLevel.setText(member.fitnessLevel != null ? member.fitnessLevel : "Beginner");
        valGender.setText(member.gender != null ? member.gender : "Unspecified");
        valContact.setText(member.contactNo + ((member.address != null && !member.address.isEmpty()) ? (" • " + member.address) : ""));
        valEmergency.setText((member.emergencyContactName != null ? member.emergencyContactName : "N/A") +
                " (" + (member.emergencyContactNo != null ? member.emergencyContactNo : "N/A") + ")");
        valPeriod.setText(latest != null ? (latest.startDate + "  ->  " + latest.endDate) : "No active period");
        var nextR = Renewal.preview(member, latest, today);
        valNextRenewal.setText(nextR.start() + "  ->  " + nextR.end());
    }
}
