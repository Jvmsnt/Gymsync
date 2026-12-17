import static swing.SwingUi.*;
import javax.swing.*;
import javax.swing.border.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;

record AdminTabs(JFrame frame, DataRepository repo) {
    JPanel buildAdminUserManagementTab(User currentUser) {
        JPanel panel = tabPanel();

        DefaultTableModel model = readOnlyModel("User ID", "Username", "Role", "First Name", "Last Name", "Contact No.", "Date Registered");
        JTable table = styledTable(model);

        Runnable refresh = () -> {
            model.setRowCount(0);
            for (User u : repo.getAllUsers()) {
                if ("Member".equalsIgnoreCase(u.role)) continue;
                model.addRow(new Object[]{
                        u.userId, "@" + u.username, u.role, u.firstName, u.lastName, u.contactNo, u.dateRegistered
                });
            }
        };
        refresh.run();

        JPanel top = createCardPanel(new FlowLayout(FlowLayout.LEFT, 10, 10));
        JButton btnAddStaff = createPrimaryButton("Add Admin / Staff Account", VectorIcon.Kind.PLUS);
        JButton btnDeleteUser = createDangerButton("Delete Selected Account", VectorIcon.Kind.TRASH);
        top.add(btnAddStaff);
        top.add(btnDeleteUser);

        btnAddStaff.addActionListener(e -> {
            JTextField tfUser = createStyledTextField("");
            JPasswordField pfPass = createStyledPasswordField();
            JComboBox<String> cbRole = createStyledComboBox(new String[]{"Staff", "Admin"});
            JTextField tfFirst = createStyledTextField("");
            JTextField tfLast = createStyledTextField("");
            JTextField tfContact = createStyledTextField("09");

            Object[] fields = {
                    "Username *:", tfUser,
                    "Password (min 12 chars) *:", pfPass,
                    "Role *:", cbRole,
                    "First Name *:", tfFirst,
                    "Last Name *:", tfLast,
                    "Contact No. *:", tfContact
            };
            int res = JOptionPane.showConfirmDialog(frame, fields, "Create Staff / Admin Account", JOptionPane.OK_CANCEL_OPTION);
            if (res == JOptionPane.OK_OPTION) {
                String un = tfUser.getText().trim();
                String pw = new String(pfPass.getPassword()).trim();
                String fn = tfFirst.getText().trim();
                String ln = tfLast.getText().trim();
                String contact = tfContact.getText().trim();
                if (un.isEmpty() || fn.isEmpty() || ln.isEmpty() || contact.isEmpty() || contact.equals("09")) {
                    JOptionPane.showMessageDialog(frame, "Username, First Name, Last Name, and Contact No. are required.");
                    return;
                }
                if (pw.length() < 12) {
                    JOptionPane.showMessageDialog(frame, "Password must be at least 12 characters.");
                    return;
                }
                if (repo.usernameExists(un, 0)) {
                    JOptionPane.showMessageDialog(frame, "Username already exists.");
                    return;
                }
                User u = new User();
                u.username = un;
                u.role = (String) cbRole.getSelectedItem();
                u.firstName = fn;
                u.lastName = ln;
                u.contactNo = contact;
                u.dateRegistered = LocalDate.now();
                repo.saveUser(u, pw);
                refresh.run();
            }
        });

        btnDeleteUser.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) {
                JOptionPane.showMessageDialog(frame, "Please select a user account to delete.");
                return;
            }
            int modelRow = table.convertRowIndexToModel(row);
            int id = (int) model.getValueAt(modelRow, 0);
            if (id == currentUser.userId) {
                JOptionPane.showMessageDialog(frame, "You cannot delete your own active Admin account.");
                return;
            }
            String role = String.valueOf(model.getValueAt(modelRow, 2));
            if ("Admin".equalsIgnoreCase(role) && repo.countAdmins() <= 1) {
                JOptionPane.showMessageDialog(frame, "Cannot delete the last Admin account.");
                return;
            }
            String username = String.valueOf(model.getValueAt(modelRow, 1));
            int confirm = JOptionPane.showConfirmDialog(frame,
                    "Delete user account " + username + " (#" + id + ")?",
                    "Confirm Account Delete", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (confirm == JOptionPane.YES_OPTION) {
                repo.deleteUser(id);
                refresh.run();
            }
        });

        panel.putClientProperty("onTabSelected", refresh);
        panel.add(top, BorderLayout.NORTH);
        panel.add(wrapTableScrollPane(table), BorderLayout.CENTER);
        return panel;
    }

    private JPanel wrapReportTable(String title, DefaultTableModel model) {
        JTable table = styledTable(model);
        JPanel box = createCardPanel(new BorderLayout(0, 10));
        box.setBorder(new EmptyBorder(14, 14, 14, 14));
        JLabel lbl = label(title, Font.BOLD, 14, TEXT_PRIMARY);
        box.add(lbl, BorderLayout.NORTH);
        box.add(wrapTableScrollPane(table), BorderLayout.CENTER);
        return box;
    }

    JPanel buildReportsTab() {
        JPanel panel = tabPanel();

        JPanel kpiRow = transparentPanel(new GridLayout(1, 4, 12, 0));
        JPanel tablesGrid = transparentPanel(new GridLayout(1, 3, 12, 12));

        Runnable buildReportContent = () -> {
            kpiRow.removeAll();
            tablesGrid.removeAll();

            var report = MembershipReport.from(repo, LocalDate.now());
            DefaultTableModel expSoonModel = readOnlyModel("Member", "End Date", "Remaining");

            for (var row : report.expiring()) {
                expSoonModel.addRow(new Object[]{row.name(), row.endDate(), row.days() + " days"});
            }

            DefaultTableModel summaryModel = readOnlyModel("Pass Status", "Members", "Share");
            summaryModel.addRow(new Object[]{"Active Passes", report.active(),
                    report.share(report.active())});
            summaryModel.addRow(new Object[]{"Expired Passes", report.expired(),
                    report.share(report.expired())});
            summaryModel.addRow(new Object[]{"Total Registered", report.total(), "100.0%"});

            DefaultTableModel renewalsModel = readOnlyModel("Month (YYYY-MM)", "Renewals");
            for (var entry : report.months().entrySet()) {
                renewalsModel.addRow(new Object[]{entry.getKey().toString(), entry.getValue().count()});
            }

            kpiRow.add(createKpiStatCard("TOTAL MEMBERS", String.valueOf(report.total()), "Registered Athletes", TEXT_MUTED, VectorIcon.Kind.USERS));
            kpiRow.add(createKpiStatCard("ACTIVE PASSES", String.valueOf(report.active()), "Cleared for Entry", NEON_EMERALD, VectorIcon.Kind.CHECK));
            kpiRow.add(createKpiStatCard("EXPIRED PASSES", String.valueOf(report.expired()), "Needs Renewal", CORAL_RED, VectorIcon.Kind.REFRESH));
            kpiRow.add(createKpiStatCard("EXPIRING <= 7 DAYS", String.valueOf(report.expiring().size()), "Upcoming Renewals", AMBER_GOLD, VectorIcon.Kind.BELL));

            tablesGrid.add(wrapReportTable("1. Active vs. Expired Summary", summaryModel));
            tablesGrid.add(wrapReportTable("2. Expiring Within 7 Days", expSoonModel));
            tablesGrid.add(wrapReportTable("3. Monthly Renewals Log", renewalsModel));

            panel.revalidate();
            panel.repaint();
        };
        buildReportContent.run();

        JButton btnRefresh = createSecondaryButton("Refresh Analytics", VectorIcon.Kind.REFRESH, TEXT_SECONDARY);
        btnRefresh.addActionListener(e -> buildReportContent.run());
        JButton btnExportCsv = createPrimaryButton("Export Reports CSV", VectorIcon.Kind.DOWNLOAD);
        btnExportCsv.addActionListener(e -> exportReportsCsv());
        JPanel south = transparentPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        south.add(btnExportCsv);
        south.add(btnRefresh);

        panel.putClientProperty("onTabSelected", buildReportContent);
        panel.add(kpiRow, BorderLayout.NORTH);
        panel.add(tablesGrid, BorderLayout.CENTER);
        panel.add(south, BorderLayout.SOUTH);
        return panel;
    }

    private void exportReportsCsv() {
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("Export GymSync Management Reports (CSV)");
        fc.setSelectedFile(new java.io.File("gymsync_reports_" + LocalDate.now() + ".csv"));
        if (fc.showSaveDialog(frame) != JFileChooser.APPROVE_OPTION) return;

        java.io.File target = fc.getSelectedFile();
        if (!target.getName().toLowerCase(Locale.ROOT).endsWith(".csv")) {
            target = new java.io.File(target.getParentFile(), target.getName() + ".csv");
        }

        var report = MembershipReport.from(repo, LocalDate.now());
        StringBuilder csv = new StringBuilder();
        csv.append("Report 1: Active vs. Expired Summary\nPass Status,Members,Share\n");
        csv.append("Active Passes,").append(report.active()).append(',')
                .append(report.share(report.active())).append('\n');
        csv.append("Expired Passes,").append(report.expired()).append(',')
                .append(report.share(report.expired())).append('\n');
        csv.append("Total Registered,").append(report.total()).append(",100.0%\n\n");
        csv.append("Report 2: Memberships Expiring Within 7 Days\nMember,End Date,Days Remaining\n");
        for (var r : report.expiring()) {
            csv.append(GymsyncCodec.csvCell(r.name())).append(',').append(r.endDate()).append(',').append(r.days()).append('\n');
        }
        csv.append("\nReport 3: Monthly Renewals Log\nMonth (YYYY-MM),Renewals\n");
        for (var entry : report.months().entrySet()) {
            csv.append(entry.getKey()).append(',').append(entry.getValue().count()).append('\n');
        }

        try {
            java.nio.file.Files.writeString(target.toPath(), csv.toString(), StandardCharsets.UTF_8);
            JOptionPane.showMessageDialog(frame, "Exported management summary reports to:\n" + target.getAbsolutePath(),
                    "CSV Export Complete", JOptionPane.INFORMATION_MESSAGE);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(frame, "Could not export CSV file: " + ex.getMessage(),
                    "Export Failed", JOptionPane.ERROR_MESSAGE);
        }
    }

}
