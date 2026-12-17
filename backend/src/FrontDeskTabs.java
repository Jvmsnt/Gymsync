import static swing.SwingUi.*;
import javax.swing.*;
import javax.swing.border.*;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;
import java.awt.*;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.List;

record FrontDeskTabs(JFrame frame, DataRepository repo) {
    JPanel buildFrontDeskMemberTab(boolean allowDelete) {
        JPanel container = tabPanel();

        // Summary cards
        JPanel kpiStrip = transparentPanel(new GridLayout(1, 4, 12, 0));

        // Search, status filters, and new member button
        JPanel toolbar = createCardPanel(new BorderLayout(12, 0));
        toolbar.setBorder(new EmptyBorder(10, 14, 10, 14));

        JPanel leftTools = transparentPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        JTextField searchField = createStyledTextField("");
        searchField.setColumns(22);
        searchField.putClientProperty("JTextField.placeholderText", "Search name, @username, phone...");
        searchField.putClientProperty("JTextField.leadingIcon", new VectorIcon(VectorIcon.Kind.SEARCH, 15, TEXT_MUTED));
        searchField.putClientProperty("JTextField.showClearButton", true);

        ButtonGroup filterGroup = new ButtonGroup();
        JToggleButton pillAll = createFilterPill("All", true);
        JToggleButton pillActive = createFilterPill("Active", false);
        JToggleButton pillExpiring = createFilterPill("Expiring", false);
        JToggleButton pillExpired = createFilterPill("Expired", false);
        for (JToggleButton p : new JToggleButton[]{pillAll, pillActive, pillExpiring, pillExpired}) {
            filterGroup.add(p);
        }

        leftTools.add(searchField);
        leftTools.add(Box.createHorizontalStrut(4));
        leftTools.add(pillAll);
        leftTools.add(pillActive);
        leftTools.add(pillExpiring);
        leftTools.add(pillExpired);

        JButton btnRegister = createPrimaryButton("New Member", VectorIcon.Kind.PLUS);
        toolbar.add(leftTools, BorderLayout.WEST);
        toolbar.add(btnRegister, BorderLayout.EAST);

        JPanel northWrap = transparentPanel(new BorderLayout(0, 12));
        northWrap.add(kpiStrip, BorderLayout.NORTH);
        northWrap.add(toolbar, BorderLayout.SOUTH);

        // Table + Inspector Split
        DefaultTableModel model = readOnlyModel("ID", "Username", "Member Name", "Contact No.", "Level", "End Date", "Balance", "Status");
        JTable table = styledTable(model);
        table.getColumnModel().getColumn(7).setCellRenderer(new StatusBadgeRenderer());
        int[] colWidths = {44, 100, 145, 112, 108, 96, 102, 92};
        for (int c = 0; c < colWidths.length; c++) {
            table.getColumnModel().getColumn(c).setPreferredWidth(colWidths[c]);
        }

        TableRowSorter<DefaultTableModel> sorter = new TableRowSorter<>(model);
        table.setRowSorter(sorter);

        Set<Integer> expiring = new HashSet<>();
        Runnable applyFilters = () -> {
            String q = searchField.getText().trim().toLowerCase(Locale.ROOT);
            sorter.setRowFilter(new RowFilter<DefaultTableModel, Integer>() {
                @Override
                public boolean include(Entry<? extends DefaultTableModel, ? extends Integer> entry) {
                    String status = entry.getStringValue(7);
                    if (pillActive.isSelected() && !"Active".equals(status)) return false;
                    if (pillExpired.isSelected() && !"Expired".equals(status)) return false;
                    if (pillExpiring.isSelected() && !expiring.contains(entry.getValue(0))) return false;
                    if (!q.isEmpty()) {
                        for (int c = 0; c < entry.getValueCount(); c++) {
                            if (String.valueOf(entry.getValue(c)).toLowerCase(Locale.ROOT).contains(q)) return true;
                        }
                        return false;
                    }
                    return true;
                }
            });
            if (table.getRowCount() > 0) {
                table.setRowSelectionInterval(0, 0);
            }
        };

        Runnable refresh = () -> {
            int selectedUserId = -1;
            int prevViewRow = table.getSelectedRow();
            if (prevViewRow >= 0) {
                selectedUserId = (int) model.getValueAt(table.convertRowIndexToModel(prevViewRow), 0);
            }
            model.setRowCount(0);
            LocalDate today = LocalDate.now();
            int total = 0, active = 0, expired = 0;
            expiring.clear();
            var latestByMember = Membership.latestByMember(repo.getAllMemberships());
            for (User m : repo.getMembers()) {
                total++;
                Membership latest = latestByMember.get(m.userId);
                String endStr = latest != null ? latest.endDate.toString() : "N/A";
                String status = latest != null ? latest.getComputedStatus(today) : "Expired";
                long daysLeft = latest != null ? latest.getDaysRemaining(today) : -999;
                if ("Active".equalsIgnoreCase(status)) {
                    active++;
                    if (daysLeft >= 0 && daysLeft <= 7) expiring.add(m.userId);
                } else {
                    expired++;
                }
                String daysStr = latest != null
                        ? (daysLeft >= 0 ? daysLeft + "d left" : Math.abs(daysLeft) + "d overdue")
                        : "None";
                model.addRow(new Object[]{
                        m.userId, "@" + m.username, m.getFullName(), m.contactNo,
                        m.fitnessLevel != null ? m.fitnessLevel : "Beginner",
                        endStr, daysStr, status
                });
            }

            kpiStrip.removeAll();
            kpiStrip.add(createKpiStatCard("TOTAL MEMBERS", String.valueOf(total), "Registered athletes", TEXT_MUTED, VectorIcon.Kind.USERS));
            kpiStrip.add(createKpiStatCard("ACTIVE PASSES", String.valueOf(active), "Cleared for entry", NEON_EMERALD, VectorIcon.Kind.CHECK));
            kpiStrip.add(createKpiStatCard("EXPIRING <= 7D", String.valueOf(expiring.size()), "Due for renewal", AMBER_GOLD, VectorIcon.Kind.BELL));
            kpiStrip.add(createKpiStatCard("EXPIRED", String.valueOf(expired), "Access blocked", CORAL_RED, VectorIcon.Kind.REFRESH));
            kpiStrip.revalidate();
            kpiStrip.repaint();

            applyFilters.run();
            if (selectedUserId != -1) {
                for (int vr = 0; vr < table.getRowCount(); vr++) {
                    int mr = table.convertRowIndexToModel(vr);
                    if ((int) model.getValueAt(mr, 0) == selectedUserId) {
                        table.setRowSelectionInterval(vr, vr);
                        break;
                    }
                }
            }
        };

        java.util.function.Consumer<User> doRenewMember = target -> {
            Membership latest = repo.getLatestMembership(target.userId);
            LocalDate today = LocalDate.now();
            String currentStatus = latest != null ? latest.getComputedStatus(today) : "Expired";
            var renewalDates = Renewal.preview(target, latest, today);
            String ruleExplanation = "Active".equalsIgnoreCase(currentStatus)
                    ? "Member is currently ACTIVE (expires " + latest.endDate + ").\nNew 1-month period starts on current end date."
                    : "Member is currently EXPIRED.\nNew 1-month period starts today (" + today + ").";
            int confirm = JOptionPane.showConfirmDialog(frame,
                    "Confirm 1-Month Renewal for " + target.getFullName() + "?\n\n" +
                    ruleExplanation + "\n\nNew Period: " + renewalDates.start() + " -> " + renewalDates.end(),
                    "Confirm Monthly Renewal", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
            if (confirm == JOptionPane.YES_OPTION) {
                try {
                    repo.renew(target.userId, LocalDate.now(), renewalDates.revision());
                } catch (ConcurrentModificationException changed) {
                    refresh.run();
                    JOptionPane.showMessageDialog(frame, changed.getMessage());
                    return;
                }
                refresh.run();
                JOptionPane.showMessageDialog(frame,
                        "Membership renewed for " + target.getFullName() + " through " + renewalDates.end() + ".",
                        "Renewal Complete", JOptionPane.INFORMATION_MESSAGE);
            }
        };

        java.util.function.Consumer<User> doEditMember = target -> showMemberRegistrationDialog(target, refresh);

        java.util.function.Consumer<User> doDeleteMember = target -> {
            int confirm = JOptionPane.showConfirmDialog(frame,
                    "Delete Member #" + target.userId + " (" + target.getFullName() + ") and all memberships/plans?",
                    "Confirm Delete", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (confirm == JOptionPane.YES_OPTION) {
                repo.deleteUser(target.userId);
                refresh.run();
            }
        };

        MemberInspectorPanel inspector = new MemberInspectorPanel(allowDelete, doRenewMember, doEditMember, doDeleteMember);

        onSearchChange(searchField, applyFilters);
        for (JToggleButton p : new JToggleButton[]{pillAll, pillActive, pillExpiring, pillExpired}) {
            p.addActionListener(e -> applyFilters.run());
        }

        table.getSelectionModel().addListSelectionListener(e -> {
            int viewRow = table.getSelectedRow();
            if (viewRow < 0) {
                inspector.setMemberData(null, null);
                return;
            }
            int userId = (int) model.getValueAt(table.convertRowIndexToModel(viewRow), 0);
            User selected = repo.findUser(userId);
            if (selected != null) {
                inspector.setMemberData(selected, repo.getLatestMembership(userId));
            }
        });

        btnRegister.addActionListener(e -> showMemberRegistrationDialog(null, refresh));
        refresh.run();

        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, wrapTableScrollPane(table), inspector);
        splitPane.setResizeWeight(1.0);
        splitPane.setContinuousLayout(true);
        splitPane.setBorder(null);
        splitPane.setOpaque(false);

        container.putClientProperty("onTabSelected", refresh);
        container.add(northWrap, BorderLayout.NORTH);
        container.add(splitPane, BorderLayout.CENTER);
        return container;
    }

    JPanel buildWalkInTab(boolean allowDelete) {
        JPanel container = tabPanel();

        JPanel kpiStrip = transparentPanel(new GridLayout(1, 3, 12, 0));

        // Quick check-in form bar
        JPanel checkInCard = createCardPanel(new BorderLayout(12, 8));
        checkInCard.setBorder(new EmptyBorder(12, 14, 12, 14));
        JLabel formTitle = label("Quick Walk-In Check-In (No Account Required)", Font.BOLD, 12, TEXT_PRIMARY);

        JPanel fieldsRow = transparentPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        JTextField tfName = createStyledTextField("");
        tfName.setColumns(14);
        tfName.putClientProperty("JTextField.placeholderText", "Guest full name *");
        JTextField tfContact = createStyledTextField("");
        tfContact.setColumns(10);
        tfContact.putClientProperty("JTextField.placeholderText", "Contact (optional)");
        JComboBox<String> cbRate = createStyledComboBox(RateTier.names());
        JTextField tfDiscountId = createStyledTextField("");
        tfDiscountId.setColumns(11);
        tfDiscountId.putClientProperty("JTextField.placeholderText", "Discount ID *");
        tfDiscountId.setEnabled(false);
        JTextField tfFee = createStyledTextField(String.valueOf(RateTier.REGULAR.walkIn));
        tfFee.setColumns(5);
        tfFee.putClientProperty("JTextField.placeholderText", "Fee");
        JTextField tfNotes = createStyledTextField("");
        tfNotes.setColumns(12);
        tfNotes.putClientProperty("JTextField.placeholderText", "Notes (optional)");
        JButton btnCheckIn = createPrimaryButton("Check In Guest", VectorIcon.Kind.PLUS);

        cbRate.addActionListener(ev -> {
            String rate = (String) cbRate.getSelectedItem();
            boolean needsId = RateTier.forRecord(rate).needsId();
            tfDiscountId.setEnabled(needsId);
            if (!needsId) tfDiscountId.setText("");
            tfFee.setText(String.valueOf(RateTier.forRecord(rate).walkIn));
        });

        fieldsRow.add(tfName);
        fieldsRow.add(tfContact);
        fieldsRow.add(cbRate);
        fieldsRow.add(tfDiscountId);
        fieldsRow.add(new JLabel("Fee (PHP):"));
        fieldsRow.add(tfFee);
        fieldsRow.add(tfNotes);
        checkInCard.add(formTitle, BorderLayout.NORTH);
        checkInCard.add(fieldsRow, BorderLayout.CENTER);
        checkInCard.add(btnCheckIn, BorderLayout.EAST);

        // Filter & action toolbar
        JPanel toolbar = createCardPanel(new BorderLayout(12, 0));
        toolbar.setBorder(new EmptyBorder(10, 14, 10, 14));

        JPanel leftTools = transparentPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        JTextField searchField = createStyledTextField("");
        searchField.setColumns(18);
        searchField.putClientProperty("JTextField.placeholderText", "Search guest or phone...");
        searchField.putClientProperty("JTextField.leadingIcon", new VectorIcon(VectorIcon.Kind.SEARCH, 15, TEXT_MUTED));
        searchField.putClientProperty("JTextField.showClearButton", true);

        ButtonGroup filterGroup = new ButtonGroup();
        JToggleButton pillToday = createFilterPill("Today", true);
        JToggleButton pillInside = createFilterPill("Inside", false);
        JToggleButton pillAll = createFilterPill("All", false);
        for (JToggleButton p : new JToggleButton[]{pillToday, pillInside, pillAll}) {
            filterGroup.add(p);
        }
        leftTools.add(searchField);
        leftTools.add(Box.createHorizontalStrut(4));
        leftTools.add(pillToday);
        leftTools.add(pillInside);
        leftTools.add(pillAll);

        JPanel rightActions = transparentPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        JButton btnTimeOut = createSecondaryButton("Time Out", VectorIcon.Kind.CHECK, NEON_EMERALD);
        JButton btnUpgrade = createSecondaryButton("Upgrade to Monthly", VectorIcon.Kind.REFRESH, ELECTRIC_INDIGO);
        JButton btnDelete = allowDelete ? createDangerButton("Delete", VectorIcon.Kind.TRASH) : null;
        rightActions.add(btnTimeOut);
        rightActions.add(btnUpgrade);
        if (btnDelete != null) rightActions.add(btnDelete);

        toolbar.add(leftTools, BorderLayout.WEST);
        toolbar.add(rightActions, BorderLayout.EAST);

        JPanel northWrap = transparentPanel(new BorderLayout(0, 10));
        JPanel topBars = transparentPanel(new BorderLayout(0, 10));
        topBars.add(checkInCard, BorderLayout.NORTH);
        topBars.add(toolbar, BorderLayout.SOUTH);
        northWrap.add(kpiStrip, BorderLayout.NORTH);
        northWrap.add(topBars, BorderLayout.SOUTH);

        DefaultTableModel model = readOnlyModel("ID", "Guest Name", "Contact", "Date", "Time In", "Time Out", "Fee (PHP)", "Status", "Notes");
        JTable table = styledTable(model);
        table.getColumnModel().getColumn(7).setCellRenderer(new StatusBadgeRenderer());
        int[] widths = {44, 150, 115, 92, 82, 82, 84, 96, 175};
        for (int c = 0; c < widths.length; c++) {
            table.getColumnModel().getColumn(c).setPreferredWidth(widths[c]);
        }

        Runnable refresh = () -> {
            LocalDate today = LocalDate.now();
            String q = searchField.getText().trim().toLowerCase(Locale.ROOT);
            String mode = pillInside.isSelected() ? "inside" : (pillAll.isSelected() ? "all" : "today");

            List<WalkInVisit> all = repo.getWalkIns();
            int todayCount = 0;
            int insideCount = 0;
            double todayFees = 0.0;
            for (WalkInVisit w : all) {
                if (today.equals(w.visitDate)) {
                    todayCount++;
                    todayFees += w.feePaid;
                }
                if (w.isCheckedIn()) insideCount++;
            }

            kpiStrip.removeAll();
            kpiStrip.add(createKpiStatCard("TODAY'S WALK-INS", String.valueOf(todayCount), "Day pass guests today", TEXT_MUTED, VectorIcon.Kind.USERS));
            kpiStrip.add(createKpiStatCard("CURRENTLY INSIDE", String.valueOf(insideCount), "Not yet timed out", NEON_EMERALD, VectorIcon.Kind.CHECK));
            kpiStrip.add(createKpiStatCard("TODAY'S WALK-IN FEES (PHP)", String.format(Locale.US, "%.2f", todayFees), "Collected day passes", AMBER_GOLD, VectorIcon.Kind.CHART));
            kpiStrip.revalidate();
            kpiStrip.repaint();

            model.setRowCount(0);
            for (WalkInVisit w : all) {
                if ("today".equals(mode) && !today.equals(w.visitDate)) continue;
                if ("inside".equals(mode) && !w.isCheckedIn()) continue;
                if (!q.isEmpty()) {
                    String hay = (w.fullName + " " + (w.contactNo != null ? w.contactNo : "") + " " + (w.notes != null ? w.notes : "")).toLowerCase(Locale.ROOT);
                    if (!hay.contains(q)) continue;
                }
                String st = w.isUpgraded() ? "Upgraded" : (w.isCheckedIn() ? "Inside" : "Checked Out");
                model.addRow(new Object[]{
                        w.walkinId,
                        w.fullName,
                        (w.contactNo != null && !w.contactNo.isEmpty()) ? w.contactNo : "-",
                        w.visitDate != null ? w.visitDate.toString() : "",
                        w.timeIn != null ? w.timeIn : "",
                        w.timeOut != null ? w.timeOut : "-",
                        String.format(Locale.US, "%.2f", w.feePaid),
                        st,
                        (w.notes != null && !w.notes.isEmpty()) ? w.notes : "-"
                });
            }
            if (table.getRowCount() > 0) table.setRowSelectionInterval(0, 0);
        };

        btnCheckIn.addActionListener(e -> {
            String name = tfName.getText().trim();
            if (name.isEmpty()) {
                JOptionPane.showMessageDialog(frame, "Guest full name is required.", "Validation Error", JOptionPane.WARNING_MESSAGE);
                return;
            }
            String rateType = RateTier.normalize((String) cbRate.getSelectedItem());
            if (rateType == null) rateType = "Regular";
            String discountId = tfDiscountId.getText().trim();
            if (RateTier.forRecord(rateType).needsId() && discountId.isEmpty()) {
                JOptionPane.showMessageDialog(frame, "ID number is required for " + rateType + " rate.", "Validation Error", JOptionPane.WARNING_MESSAGE);
                return;
            }
            double fee;
            try {
                fee = Double.parseDouble(tfFee.getText().trim());
                if (Double.isNaN(fee) || Double.isInfinite(fee) || fee < 0) throw new NumberFormatException();
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(frame, "Day fee must be a valid non-negative number.", "Validation Error", JOptionPane.WARNING_MESSAGE);
                return;
            }
            repo.addWalkIn(name, tfContact.getText().trim(), rateType, discountId, fee, tfNotes.getText().trim());
            tfName.setText("");
            tfContact.setText("");
            cbRate.setSelectedItem("Regular");
            tfDiscountId.setText("");
            tfDiscountId.setEnabled(false);
            tfFee.setText(String.valueOf(RateTier.REGULAR.walkIn));
            tfNotes.setText("");
            refresh.run();
        });

        btnTimeOut.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) return;
            int id = (int) model.getValueAt(row, 0);
            repo.checkOutWalkIn(id);
            refresh.run();
        });

        btnUpgrade.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) return;
            int id = (int) model.getValueAt(row, 0);
            WalkInVisit w = repo.getWalkInById(id);
            if (w == null) return;
            if (w.isUpgraded()) {
                JOptionPane.showMessageDialog(frame, "This walk-in guest has already been upgraded to a monthly member.", "Already Upgraded", JOptionPane.INFORMATION_MESSAGE);
                return;
            }
            String[] parts = w.fullName.trim().split("\\s+", 2);
            String first = parts.length > 0 ? parts[0] : "";
            String last = parts.length > 1 ? parts[1] : "";
            showMemberRegistrationDialog(null, first, last, w.contactNo, w.walkinId, refresh);
        });

        if (btnDelete != null) {
            btnDelete.addActionListener(e -> {
                int row = table.getSelectedRow();
                if (row < 0) return;
                int id = (int) model.getValueAt(row, 0);
                String name = String.valueOf(model.getValueAt(row, 1));
                int confirm = JOptionPane.showConfirmDialog(frame,
                        "Delete walk-in record #" + id + " (" + name + ")?",
                        "Confirm Delete", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
                if (confirm == JOptionPane.YES_OPTION) {
                    repo.deleteWalkIn(id);
                    refresh.run();
                }
            });
        }

        onSearchChange(searchField, refresh);
        for (JToggleButton p : new JToggleButton[]{pillToday, pillInside, pillAll}) {
            p.addActionListener(e -> refresh.run());
        }

        refresh.run();
        container.putClientProperty("onTabSelected", refresh);
        container.add(northWrap, BorderLayout.NORTH);
        container.add(wrapTableScrollPane(table), BorderLayout.CENTER);
        return container;
    }

    private void showMemberRegistrationDialog(User existing, Runnable onComplete) {
        showMemberRegistrationDialog(existing, "", "", "09", null, onComplete);
    }

    private void showMemberRegistrationDialog(User existing, String prefillFirst, String prefillLast,
                                              String prefillContact, Integer upgradeWalkInId, Runnable onComplete) {
        boolean isNew = (existing == null);
        String dlgTitle = isNew
                ? (upgradeWalkInId != null
                        ? "Upgrade Walk-In to Monthly Member (+ 1-Month Pass)"
                        : "Register New Gym Member (+ Automatic 1-Month Pass)")
                : "Edit Member Profile - " + existing.getFullName();
        JDialog dlg = new JDialog(frame, dlgTitle, true);
        dlg.setSize(580, 640);
        dlg.setLocationRelativeTo(frame);
        dlg.getContentPane().setBackground(BG_OBSIDIAN);
        dlg.setLayout(new BorderLayout(10, 10));

        JPanel form = new JPanel(new GridLayout(11, 2, 12, 10));
        form.setBackground(BG_SURFACE);
        form.setBorder(new EmptyBorder(18, 24, 14, 24));

        String suggestedUser = "";
        if (isNew && prefillFirst != null && !prefillFirst.trim().isEmpty()) {
            suggestedUser = (prefillFirst.trim() + (prefillLast != null && !prefillLast.trim().isEmpty() ? "_" + prefillLast.trim().charAt(0) : ""))
                    .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "");
        }

        JTextField tfUsername  = createStyledTextField(isNew ? suggestedUser : existing.username);
        JPasswordField pfPass  = createStyledPasswordField();
        JTextField tfFirst     = createStyledTextField(isNew ? (prefillFirst != null ? prefillFirst : "") : existing.firstName);
        JTextField tfLast      = createStyledTextField(isNew ? (prefillLast != null ? prefillLast : "") : existing.lastName);
        JTextField tfContact   = createStyledTextField(isNew ? ((prefillContact != null && !prefillContact.trim().isEmpty()) ? prefillContact : "09") : existing.contactNo);
        JTextField tfBirthdate = createStyledTextField(isNew ? "" : (existing.birthdate != null ? existing.birthdate.toString() : ""));
        JComboBox<String> cbGender = createStyledComboBox(new String[]{"Male", "Female", "Other", "Prefer not to say"});
        if (!isNew && existing.gender != null) cbGender.setSelectedItem(existing.gender);
        JTextField tfAddress   = createStyledTextField(isNew ? "" : (existing.address != null ? existing.address : ""));
        JTextField tfEmName    = createStyledTextField(isNew ? "" : (existing.emergencyContactName != null ? existing.emergencyContactName : ""));
        JTextField tfEmPhone   = createStyledTextField(isNew ? "09" : (existing.emergencyContactNo != null ? existing.emergencyContactNo : ""));
        JComboBox<String> cbFitness = createStyledComboBox(new String[]{"Beginner", "Intermediate", "Advanced"});
        if (!isNew && existing.fitnessLevel != null) cbFitness.setSelectedItem(existing.fitnessLevel);

        addFormRow(form, "Username *:", tfUsername);
        addFormRow(form, isNew ? "Password *:" : "New Password (optional):", pfPass);
        addFormRow(form, "First Name *:", tfFirst);
        addFormRow(form, "Last Name *:", tfLast);
        addFormRow(form, "Contact No. *:", tfContact);
        addFormRow(form, "Emergency Contact Name *:", tfEmName);
        addFormRow(form, "Emergency Contact No. *:", tfEmPhone);
        addFormRow(form, "Fitness Level *:", cbFitness);
        addFormRow(form, "Gender (optional):", cbGender);
        addFormRow(form, "Birthdate (YYYY-MM-DD, optional):", tfBirthdate);
        addFormRow(form, "Address (optional):", tfAddress);

        LocalDate start = LocalDate.now();
        LocalDate end = start.plusMonths(1);
        JLabel membershipNote = new JLabel(isNew
                ? "Automatic 1-Month Pass will be activated: " + start + " -> " + end
                : "Updating member profile details.");
        membershipNote.setFont(new Font("SansSerif", Font.BOLD, 12));
        membershipNote.setForeground(NEON_EMERALD);
        membershipNote.setBorder(new EmptyBorder(8, 24, 4, 24));

        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 12));
        btnPanel.setBackground(BG_OBSIDIAN);
        JButton btnCancel = createSecondaryButton("Cancel", null, null);
        JButton btnSave = createPrimaryButton(isNew ? "Activate Member Pass" : "Save Changes", VectorIcon.Kind.CHECK);
        btnCancel.addActionListener(e -> dlg.dispose());

        btnSave.addActionListener(e -> {
            String uname = tfUsername.getText().trim();
            String rawPass = new String(pfPass.getPassword()).trim();
            String fn = tfFirst.getText().trim();
            String ln = tfLast.getText().trim();
            String contact = tfContact.getText().trim();
            String bdateStr = tfBirthdate.getText().trim();
            String addr = tfAddress.getText().trim();
            String emName = tfEmName.getText().trim();
            String emPhone = tfEmPhone.getText().trim();

            if (uname.isEmpty() || fn.isEmpty() || ln.isEmpty() || contact.isEmpty() || contact.equals("09")) {
                JOptionPane.showMessageDialog(dlg, "Username, First Name, Last Name, and a valid Contact No. are required (*).",
                        "Validation Error", JOptionPane.WARNING_MESSAGE);
                return;
            }
            if (emName.isEmpty() || emPhone.isEmpty() || emPhone.equals("09")) {
                JOptionPane.showMessageDialog(dlg, "Emergency Contact Name and Phone No. are mandatory (*).",
                        "Emergency Contact Required", JOptionPane.WARNING_MESSAGE);
                return;
            }
            if (isNew && rawPass.length() < 4) {
                JOptionPane.showMessageDialog(dlg, "Password is required and must be at least 4 characters.",
                        "Validation Error", JOptionPane.WARNING_MESSAGE);
                return;
            }
            if (repo.usernameExists(uname, isNew ? 0 : existing.userId)) {
                JOptionPane.showMessageDialog(dlg, "Username '" + uname + "' is already taken.",
                        "Duplicate Username", JOptionPane.ERROR_MESSAGE);
                return;
            }
            LocalDate parsedBirthdate = null;
            if (!bdateStr.isEmpty()) {
                try {
                    parsedBirthdate = LocalDate.parse(bdateStr);
                } catch (DateTimeParseException ex) {
                    JOptionPane.showMessageDialog(dlg, "Birthdate must be in YYYY-MM-DD format, or left blank.",
                            "Invalid Date Format", JOptionPane.WARNING_MESSAGE);
                    return;
                }
            }

            User u = isNew ? new User() : existing.draft();
            u.username = uname;
            u.role = "Member";
            u.firstName = fn;
            u.lastName = ln;
            u.contactNo = contact;
            u.birthdate = parsedBirthdate;
            u.gender = (String) cbGender.getSelectedItem();
            u.address = addr;
            u.emergencyContactName = emName;
            u.emergencyContactNo = emPhone;
            u.fitnessLevel = (String) cbFitness.getSelectedItem();

            if (isNew) {
                repo.registerMemberWithPass(u, rawPass, start, end, upgradeWalkInId);
            } else {
                repo.saveUser(u, rawPass);
            }
            onComplete.run();
            dlg.dispose();
            JOptionPane.showMessageDialog(frame,
                    isNew ? "Member " + u.getFullName() + " registered!\n1-Month Pass active: " + start + " to " + end + "."
                          : "Profile updated for " + u.getFullName() + ".",
                    "Success", JOptionPane.INFORMATION_MESSAGE);
        });

        btnPanel.add(btnCancel);
        btnPanel.add(btnSave);

        JPanel southBox = new JPanel(new BorderLayout());
        southBox.setBackground(BG_OBSIDIAN);
        southBox.add(membershipNote, BorderLayout.NORTH);
        southBox.add(btnPanel, BorderLayout.SOUTH);

        dlg.add(form, BorderLayout.CENTER);
        dlg.add(southBox, BorderLayout.SOUTH);
        dlg.setVisible(true);
    }

    private void addFormRow(JPanel form, String labelText, JComponent field) {
        JLabel l = label(labelText, Font.BOLD, 12, TEXT_SECONDARY);
        form.add(l);
        form.add(field);
    }

    JPanel buildAlertListTab() {
        JPanel panel = tabPanel();

        JPanel banner = createCardPanel(new BorderLayout());
        banner.setBorder(new CompoundBorder(
                new MatteBorder(0, 4, 0, 0, CORAL_RED),
                new EmptyBorder(12, 16, 12, 16)
        ));
        JLabel info = label("Expiring & Expired Memberships (Within 7 Days)", Font.BOLD, 14, TEXT_PRIMARY);

        DefaultTableModel model = readOnlyModel("ID", "Member Name", "Contact No.", "Emergency Contact", "End Date", "Alert Status", "Timeline");
        JTable table = styledTable(model);
        table.getColumnModel().getColumn(5).setCellRenderer(new StatusBadgeRenderer());

        Runnable loadAlerts = () -> {
            model.setRowCount(0);
            LocalDate today = LocalDate.now();
            for (var alert : MembershipAlert.from(repo, today)) {
                var m = alert.member();
                model.addRow(new Object[]{
                        m.userId, m.getFullName(), m.contactNo,
                        m.emergencyContactName + " (" + m.emergencyContactNo + ")",
                        alert.endDate(), alert.status(), alert.timeline()
                });
            }
        };
        loadAlerts.run();

        JButton btnRefresh = createSecondaryButton("Refresh Radar", VectorIcon.Kind.REFRESH, TEXT_SECONDARY);
        btnRefresh.addActionListener(e -> loadAlerts.run());

        banner.add(info, BorderLayout.WEST);
        banner.add(btnRefresh, BorderLayout.EAST);

        panel.putClientProperty("onTabSelected", loadAlerts);
        panel.add(banner, BorderLayout.NORTH);
        panel.add(wrapTableScrollPane(table), BorderLayout.CENTER);
        return panel;
    }

}
