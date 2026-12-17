import static swing.SwingUi.*;
import javax.swing.*;
import javax.swing.border.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.*;
import java.time.LocalDate;
import java.util.*;
import java.util.List;

record WorkoutTabs(JFrame frame, DataRepository repo) {
    JPanel buildExerciseLibraryTab() {
        JPanel panel = tabPanel();

        DefaultTableModel model = readOnlyModel("ID", "Workout Name", "Target Muscle", "Level", "Equipment", "Form Cues");
        JTable table = styledTable(model);
        table.getColumnModel().getColumn(4).setCellRenderer(new MachineBadgeRenderer());

        WorkoutVisualCard visualCard = new WorkoutVisualCard();

        JCheckBox chkShowMachines = new JCheckBox("Show Gym Machine Workouts", true);
        chkShowMachines.setOpaque(false);
        chkShowMachines.setForeground(TEXT_PRIMARY);
        chkShowMachines.setFont(new Font("SansSerif", Font.BOLD, 12));

        JCheckBox chkShowFree = new JCheckBox("Show Free-Weight / Bodyweight", true);
        chkShowFree.setOpaque(false);
        chkShowFree.setForeground(TEXT_PRIMARY);
        chkShowFree.setFont(new Font("SansSerif", Font.BOLD, 12));

        Runnable refresh = () -> {
            model.setRowCount(0);
            boolean showM = chkShowMachines.isSelected();
            boolean showF = chkShowFree.isSelected();
            for (Exercise ex : repo.getAllExercises()) {
                if (ex.requiresMachine() && !showM) continue;
                if (!ex.requiresMachine() && !showF) continue;
                model.addRow(new Object[]{
                        ex.exerciseId, ex.name, ex.muscleGroup, ex.difficulty, ex.getMachineBadgeText(), ex.description
                });
            }
            if (table.getRowCount() > 0) {
                table.setRowSelectionInterval(0, 0);
            } else {
                visualCard.setExercise(null);
            }
        };

        table.getSelectionModel().addListSelectionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) return;
            int id = (int) model.getValueAt(table.convertRowIndexToModel(row), 0);
            Exercise selected = repo.getExerciseById(id);
            visualCard.setExercise(selected);
        });

        chkShowMachines.addActionListener(e -> refresh.run());
        chkShowFree.addActionListener(e -> refresh.run());
        refresh.run();

        JPanel top = createCardPanel(new FlowLayout(FlowLayout.LEFT, 10, 10));
        JButton btnAdd = createPrimaryButton("Add Workout / Machine", VectorIcon.Kind.PLUS);
        JButton btnEdit = createSecondaryButton("Edit Selected", VectorIcon.Kind.EDIT, TEXT_SECONDARY);
        JButton btnDel = createDangerButton("Delete", VectorIcon.Kind.TRASH);
        top.add(btnAdd);
        top.add(btnEdit);
        top.add(btnDel);
        top.add(Box.createHorizontalStrut(12));
        top.add(chkShowMachines);
        top.add(chkShowFree);

        ActionListener addOrEdit = e -> {
            boolean isEdit = (e.getSource() == btnEdit);
            Exercise target = null;
            if (isEdit) {
                int row = table.getSelectedRow();
                if (row < 0) {
                    JOptionPane.showMessageDialog(frame, "Select a workout first.");
                    return;
                }
                int id = (int) model.getValueAt(table.convertRowIndexToModel(row), 0);
                target = repo.getExerciseById(id);
            }
            JTextField tfName = createStyledTextField(target != null ? target.name : "");
            JComboBox<String> cbGroup = createStyledComboBox(new String[]{"Chest", "Back", "Legs", "Shoulders", "Arms", "Core", "Full Body"});
            if (target != null) cbGroup.setSelectedItem(target.muscleGroup);
            JComboBox<String> cbDiff = createStyledComboBox(new String[]{"Beginner", "Intermediate", "Advanced"});
            if (target != null) cbDiff.setSelectedItem(target.difficulty);

            JCheckBox chkNeedsMachine = new JCheckBox("This workout requires a Gym Machine", target == null || target.requiresMachine());
            String[] equipOptions = new String[]{
                    "Machine: Lat Pulldown Station", "Machine: Seated Cable Row Station",
                    "Machine: Assisted Dip & Chin-Up Machine", "Machine: Converging Chest Press Machine",
                    "Machine: Pec Deck Fly Station", "Machine: Angled Smith Machine",
                    "Machine: 45-Degree Leg Press Sled", "Machine: Quad Extension Machine",
                    "Machine: Prone Leg Curl Machine", "Machine: Standing Calf Machine",
                    "Machine: Linear Hack Squat Sled", "Machine: Overhead Press Machine",
                    "Machine: Dual Adjustable Pulley Tower", "Machine: High Pulley Cable Station",
                    "Machine: Bicep Preacher Curl Machine", "Machine: Captain's Chair / Roman Chair",
                    "Machine: Abdominal Crunch Machine", "Machine: Motorized Gym Treadmill",
                    "Machine: Indoor Concept Rower", "Bodyweight", "Dumbbells", "Barbell"
            };
            JComboBox<String> cbEquip = createStyledComboBox(equipOptions);
            cbEquip.setEditable(true);
            if (target != null) cbEquip.setSelectedItem(target.equipment);

            chkNeedsMachine.addActionListener(ev -> {
                Object selItem = cbEquip.getSelectedItem();
                String selStr = selItem != null ? selItem.toString() : "";
                if (!chkNeedsMachine.isSelected()) {
                    cbEquip.setSelectedItem("Dumbbells");
                } else if (!Exercise.isMachineEquipment(selStr)) {
                    cbEquip.setSelectedItem("Machine: Lat Pulldown Station");
                }
            });

            JTextArea taDesc = new JTextArea(target != null ? target.description : "", 3, 24);
            taDesc.setLineWrap(true);
            taDesc.setWrapStyleWord(true);

            Object[] fields = {
                    "Workout Name *:", tfName,
                    "Target Muscle Group *:", cbGroup,
                    "Difficulty Level *:", cbDiff,
                    "Machine Requirement Toggle:", chkNeedsMachine,
                    "Gym Machine / Equipment *:", cbEquip,
                    "Form & Execution Cues *:", new JScrollPane(taDesc)
            };
            int res = JOptionPane.showConfirmDialog(frame, fields,
                    isEdit ? "Edit Workout & Machine Settings" : "Add New Workout / Gym Machine", JOptionPane.OK_CANCEL_OPTION);
            if (res == JOptionPane.OK_OPTION) {
                String exName = tfName.getText().trim();
                String exDesc = taDesc.getText().trim();
                if (exName.isEmpty() || exDesc.isEmpty()) {
                    JOptionPane.showMessageDialog(frame, "Workout name and instructions are required.");
                    return;
                }
                int excludeId = (isEdit && target != null) ? target.exerciseId : 0;
                if (repo.exerciseNameExists(exName, excludeId)) {
                    JOptionPane.showMessageDialog(frame, "An exercise named '" + exName + "' already exists.",
                            "Duplicate Exercise", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                Exercise ex = isEdit && target != null ? target.draft() : new Exercise();
                ex.name = exName;
                ex.muscleGroup = (String) cbGroup.getSelectedItem();
                ex.difficulty = (String) cbDiff.getSelectedItem();
                String chosenEq = cbEquip.getSelectedItem() != null ? cbEquip.getSelectedItem().toString().trim() : "Bodyweight";
                if (chosenEq.isEmpty()) chosenEq = chkNeedsMachine.isSelected() ? "Machine: Gym Station" : "Bodyweight";
                if (chkNeedsMachine.isSelected() && !Exercise.isMachineEquipment(chosenEq)) {
                    chosenEq = "Machine: " + chosenEq;
                } else if (!chkNeedsMachine.isSelected() && Exercise.isMachineEquipment(chosenEq)) {
                    chosenEq = "Dumbbells";
                }
                ex.equipment = chosenEq;
                ex.description = exDesc;
                repo.saveExercise(ex);
                refresh.run();
            }
        };
        btnAdd.addActionListener(addOrEdit);
        btnEdit.addActionListener(addOrEdit);

        btnDel.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) {
                JOptionPane.showMessageDialog(frame, "Please select an exercise to delete.");
                return;
            }
            int modelRow = table.convertRowIndexToModel(row);
            int id = (int) model.getValueAt(modelRow, 0);
            String exName = String.valueOf(model.getValueAt(modelRow, 1));
            if (repo.isExerciseUsedInPlans(id)) {
                JOptionPane.showMessageDialog(frame,
                        "Cannot delete '" + exName + "' because it is assigned to one or more Workout Plans.",
                        "Exercise In Use", JOptionPane.WARNING_MESSAGE);
                return;
            }
            int confirm = JOptionPane.showConfirmDialog(frame,
                    "Delete exercise '" + exName + "' (#" + id + ") from the library?",
                    "Confirm Exercise Delete", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (confirm == JOptionPane.YES_OPTION) {
                repo.deleteExercise(id);
                refresh.run();
            }
        });

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, wrapTableScrollPane(table), visualCard);
        split.setResizeWeight(1.0);
        split.setContinuousLayout(true);
        split.setBorder(null);
        split.setOpaque(false);

        panel.putClientProperty("onTabSelected", refresh);
        panel.add(top, BorderLayout.NORTH);
        panel.add(split, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildMemberWorkoutTab(User targetMember) {
        JPanel panel = new JPanel(new BorderLayout(0, 14));
        panel.setBackground(BG_OBSIDIAN);

        JPanel topControls = createCardPanel(new FlowLayout(FlowLayout.LEFT, 10, 10));
        JComboBox<String> cbGoal = createStyledComboBox(new String[]{"Weight Loss", "Muscle Gain", "General Fitness", "Strength Foundation"});
        JComboBox<String> cbLevel = createStyledComboBox(new String[]{"Beginner", "Intermediate", "Advanced"});
        if (targetMember.fitnessLevel != null) cbLevel.setSelectedItem(targetMember.fitnessLevel);
        JComboBox<Integer> cbDays = createStyledComboBox(new Integer[]{2, 3, 4, 5});
        cbDays.setSelectedItem(3);
        JComboBox<String> cbEquip = createStyledComboBox(new String[]{"Full Gym", "Gym Machines Only", "Dumbbells", "Bodyweight"});

        JCheckBox chkUseMachines = new JCheckBox("Include Gym Machines", true);
        chkUseMachines.setOpaque(false);
        chkUseMachines.setForeground(TEXT_PRIMARY);
        chkUseMachines.setFont(new Font("SansSerif", Font.BOLD, 12));

        JButton btnGenerate = createPrimaryButton("Generate Plan", VectorIcon.Kind.PLUS);
        JButton btnCustom = createSecondaryButton("Custom Builder", VectorIcon.Kind.EDIT, TEXT_SECONDARY);

        topControls.add(createChipLabel("GOAL"));
        topControls.add(cbGoal);
        topControls.add(createChipLabel("LEVEL"));
        topControls.add(cbLevel);
        topControls.add(createChipLabel("DAYS"));
        topControls.add(cbDays);
        topControls.add(createChipLabel("ZONE"));
        topControls.add(cbEquip);
        topControls.add(chkUseMachines);
        topControls.add(btnGenerate);
        topControls.add(btnCustom);

        JLabel planHeaderLbl = label("Current Active Workout Plan:", Font.BOLD, 13, NEON_EMERALD);

        JComboBox<WorkoutPlan> cbSavedPlans = createStyledComboBox(new WorkoutPlan[0]);
        cbSavedPlans.setMaximumRowCount(8);
        JButton btnDeletePlan = createDangerButton("Delete Plan", VectorIcon.Kind.TRASH);

        JPanel planHeaderBar = transparentPanel(new BorderLayout(10, 6));
        JPanel planSelectorBar = transparentPanel(new BorderLayout(8, 0));
        planSelectorBar.add(createChipLabel("SAVED PLANS"), BorderLayout.WEST);
        planSelectorBar.add(cbSavedPlans, BorderLayout.CENTER);
        planSelectorBar.add(btnDeletePlan, BorderLayout.EAST);
        planHeaderBar.add(planHeaderLbl, BorderLayout.NORTH);
        planHeaderBar.add(planSelectorBar, BorderLayout.SOUTH);

        DefaultTableModel exModel = readOnlyModel("Day", "Workout Name", "Target Muscle", "Equipment", "Sets", "Reps");
        JTable exTable = styledTable(exModel);
        exTable.getColumnModel().getColumn(3).setCellRenderer(new MachineBadgeRenderer());

        WorkoutVisualCard visualCard = new WorkoutVisualCard();
        final boolean[] updatingPlanCombo = {false};

        Runnable renderSelectedPlan = () -> {
            exModel.setRowCount(0);
            WorkoutPlan selected = (WorkoutPlan) cbSavedPlans.getSelectedItem();
            if (selected == null) {
                planHeaderLbl.setText("No workout plan yet - use Generate Plan or Custom Builder above.");
                visualCard.setExercise(null);
                return;
            }
            String typeTag = selected.planType != null ? selected.planType.toUpperCase(Locale.ROOT) : "PLAN";
            planHeaderLbl.setText("ACTIVE PLAN #" + selected.workoutPlanId + " [" + typeTag + "]  •  " + selected.goal);
            boolean showMachines = chkUseMachines.isSelected();
            for (WorkoutPlanExercise item : selected.exercises) {
                boolean isMach = Exercise.isMachineEquipment(item.equipment);
                if (!showMachines && isMach) continue;
                String badge = isMach ? item.equipment.replace("Machine: ", "") : ("No Machine (" + item.equipment + ")");
                exModel.addRow(new Object[]{item.dayOfWeek, item.exerciseName, item.muscleGroup, badge, item.sets + " sets", item.reps});
            }
            if (exTable.getRowCount() > 0) {
                exTable.setRowSelectionInterval(0, 0);
            } else {
                visualCard.setExercise(null);
            }
        };

        java.util.function.Consumer<Boolean> refreshPlans = selectNewest -> {
            WorkoutPlan prev = (WorkoutPlan) cbSavedPlans.getSelectedItem();
            int prevId = (!selectNewest && prev != null) ? prev.workoutPlanId : -1;
            List<WorkoutPlan> plans = repo.getWorkoutPlansByUser(targetMember.userId);
            updatingPlanCombo[0] = true;
            try {
                cbSavedPlans.removeAllItems();
                int restoreIdx = 0;
                for (int i = 0; i < plans.size(); i++) {
                    WorkoutPlan wp = plans.get(i);
                    cbSavedPlans.addItem(wp);
                    if (wp.workoutPlanId == prevId) restoreIdx = i;
                }
                boolean hasPlans = !plans.isEmpty();
                cbSavedPlans.setEnabled(hasPlans);
                btnDeletePlan.setEnabled(hasPlans);
                if (hasPlans) cbSavedPlans.setSelectedIndex(restoreIdx);
            } finally {
                updatingPlanCombo[0] = false;
            }
            renderSelectedPlan.run();
        };

        Runnable refreshPlansKeepSelection = () -> refreshPlans.accept(false);
        Runnable refreshPlansSelectNewest = () -> refreshPlans.accept(true);

        cbSavedPlans.addActionListener(e -> { if (!updatingPlanCombo[0]) renderSelectedPlan.run(); });
        btnDeletePlan.addActionListener(e -> {
            WorkoutPlan selected = (WorkoutPlan) cbSavedPlans.getSelectedItem();
            if (selected == null) return;
            int confirm = JOptionPane.showConfirmDialog(frame,
                    "Delete workout plan #" + selected.workoutPlanId + " (" + selected.goal + ")?",
                    "Confirm Delete Plan", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (confirm == JOptionPane.YES_OPTION) {
                repo.deleteWorkoutPlan(selected.workoutPlanId);
                refreshPlansSelectNewest.run();
            }
        });

        exTable.getSelectionModel().addListSelectionListener(e -> {
            int row = exTable.getSelectedRow();
            if (row < 0) return;
            String exName = exModel.getValueAt(exTable.convertRowIndexToModel(row), 1).toString();
            Exercise matched = repo.getAllExercises().stream().filter(x -> x.name.equalsIgnoreCase(exName)).findFirst().orElse(null);
            visualCard.setExercise(matched);
        });

        cbEquip.addActionListener(e -> {
            if ("Gym Machines Only".equals(cbEquip.getSelectedItem()) && !chkUseMachines.isSelected()) {
                chkUseMachines.setSelected(true);
                renderSelectedPlan.run();
            }
        });
        chkUseMachines.addActionListener(e -> {
            if (!chkUseMachines.isSelected() && "Gym Machines Only".equals(cbEquip.getSelectedItem())) {
                cbEquip.setSelectedItem("Dumbbells");
            }
            renderSelectedPlan.run();
        });

        refreshPlansSelectNewest.run();

        btnGenerate.addActionListener(e -> {
            String eqPref = (String) cbEquip.getSelectedItem();
            boolean useMach = chkUseMachines.isSelected();
            if (!useMach && ("Full Gym".equals(eqPref) || "Gym Machines Only".equals(eqPref))) eqPref = "Dumbbells";
            WorkoutPlan generated = WorkoutPlanner.generateRuleBasedPlan(
                    targetMember.userId, (String) cbGoal.getSelectedItem(), (String) cbLevel.getSelectedItem(),
                    (Integer) cbDays.getSelectedItem(), eqPref, useMach, repo.getAllExercises());
            repo.saveWorkoutPlan(generated);
            refreshPlansSelectNewest.run();
            JOptionPane.showMessageDialog(frame, "Workout plan generated: " + generated.goal,
                    "Workout Plan Ready", JOptionPane.INFORMATION_MESSAGE);
        });
        btnCustom.addActionListener(e -> showCustomPlanBuilderDialog(targetMember, refreshPlansSelectNewest));

        JPanel centerBox = transparentPanel(new BorderLayout(0, 10));
        centerBox.add(planHeaderBar, BorderLayout.NORTH);
        centerBox.add(wrapTableScrollPane(exTable), BorderLayout.CENTER);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, centerBox, visualCard);
        split.setResizeWeight(1.0);
        split.setContinuousLayout(true);
        split.setBorder(null);
        split.setOpaque(false);

        panel.putClientProperty("onTabSelected", refreshPlansKeepSelection);
        panel.add(topControls, BorderLayout.NORTH);
        panel.add(split, BorderLayout.CENTER);
        return panel;
    }

    private JLabel createChipLabel(String text) {
        JLabel l = label(text, Font.BOLD, 10, TEXT_MUTED);
        return l;
    }

    JPanel buildStaffWorkoutHelperTab() {
        JPanel wrapper = tabPanel();

        JPanel selectorBar = createCardPanel(new FlowLayout(FlowLayout.LEFT, 12, 10));
        JLabel lbl = label("Member Workout Plan:", Font.BOLD, 13, TEXT_PRIMARY);
        JComboBox<String> memberCombo = createStyledComboBox(new String[]{});
        List<User> members = new ArrayList<>();

        selectorBar.add(lbl);
        selectorBar.add(memberCombo);

        JPanel dynamicHolder = transparentPanel(new BorderLayout());

        Runnable loadSelectedMemberPlanner = () -> {
            dynamicHolder.removeAll();
            int idx = memberCombo.getSelectedIndex();
            if (idx >= 0 && idx < members.size()) {
                dynamicHolder.add(buildMemberWorkoutTab(members.get(idx)), BorderLayout.CENTER);
            }
            dynamicHolder.revalidate();
            dynamicHolder.repaint();
        };

        Runnable refreshMembers = () -> {
            int selectedUserId = -1;
            int prevIdx = memberCombo.getSelectedIndex();
            if (prevIdx >= 0 && prevIdx < members.size()) selectedUserId = members.get(prevIdx).userId;
            members.clear();
            members.addAll(repo.getMembers());
            ActionListener[] listeners = memberCombo.getActionListeners();
            for (ActionListener al : listeners) memberCombo.removeActionListener(al);
            memberCombo.removeAllItems();
            int restoreIdx = 0;
            for (int i = 0; i < members.size(); i++) {
                User m = members.get(i);
                memberCombo.addItem(m.userId + " - " + m.getFullName() + " (" + m.fitnessLevel + ")");
                if (m.userId == selectedUserId) restoreIdx = i;
            }
            if (!members.isEmpty()) memberCombo.setSelectedIndex(restoreIdx);
            for (ActionListener al : listeners) memberCombo.addActionListener(al);
            loadSelectedMemberPlanner.run();
        };

        memberCombo.addActionListener(e -> loadSelectedMemberPlanner.run());
        refreshMembers.run();

        wrapper.putClientProperty("onTabSelected", refreshMembers);
        wrapper.add(selectorBar, BorderLayout.NORTH);
        wrapper.add(dynamicHolder, BorderLayout.CENTER);
        return wrapper;
    }

    private void showCustomPlanBuilderDialog(User member, Runnable onSaved) {
        JDialog dlg = new JDialog(frame, "Custom Workout Builder - " + member.getFullName(), true);
        dlg.setSize(820, 560);
        dlg.setLocationRelativeTo(frame);
        dlg.getContentPane().setBackground(BG_OBSIDIAN);
        dlg.setLayout(new BorderLayout(12, 12));

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 12));
        top.setBackground(BG_OBSIDIAN);
        JLabel goalLbl = new JLabel("Custom Routine Title *:");
        goalLbl.setForeground(TEXT_PRIMARY);
        goalLbl.setFont(new Font("SansSerif", Font.BOLD, 13));
        JTextField tfGoal = createStyledTextField("Custom Hypertrophy & Conditioning Split");
        tfGoal.setColumns(28);
        top.add(goalLbl);
        top.add(tfGoal);

        DefaultTableModel draftModel = readOnlyModel("Day of Week", "Exercise ID", "Exercise Name", "Muscle Group", "Sets", "Reps");
        JTable draftTable = styledTable(draftModel);

        JPanel adder = createCardPanel(new FlowLayout(FlowLayout.LEFT, 8, 8));
        JComboBox<String> cbDay = createStyledComboBox(new String[]{"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"});
        JComboBox<Exercise> cbEx = createStyledComboBox(repo.getAllExercises().toArray(new Exercise[0]));
        JSpinner spSets = new JSpinner(new SpinnerNumberModel(3, 1, 10, 1));
        JTextField tfReps = createStyledTextField("10-12");
        tfReps.setColumns(6);
        JButton btnAddRow = createPrimaryButton("Add Exercise", VectorIcon.Kind.PLUS);
        JButton btnRemoveRow = createDangerButton("Remove", VectorIcon.Kind.TRASH);

        adder.add(createChipLabel("DAY"));
        adder.add(cbDay);
        adder.add(createChipLabel("EXERCISE"));
        adder.add(cbEx);
        adder.add(createChipLabel("SETS"));
        adder.add(spSets);
        adder.add(createChipLabel("REPS"));
        adder.add(tfReps);
        adder.add(btnAddRow);
        adder.add(btnRemoveRow);

        List<WorkoutPlanExercise> draftItems = new ArrayList<>();
        btnAddRow.addActionListener(e -> {
            Exercise ex = (Exercise) cbEx.getSelectedItem();
            if (ex == null) return;
            String reps = tfReps.getText().trim();
            if (reps.isEmpty()) {
                JOptionPane.showMessageDialog(dlg, "Please enter target reps (e.g., 10-12).");
                return;
            }
            WorkoutPlanExercise item = new WorkoutPlanExercise();
            item.exerciseId = ex.exerciseId;
            item.exerciseName = ex.name;
            item.muscleGroup = ex.muscleGroup;
            item.equipment = ex.equipment;
            item.dayOfWeek = (String) cbDay.getSelectedItem();
            item.sets = (Integer) spSets.getValue();
            item.reps = reps;
            draftItems.add(item);
            draftModel.addRow(new Object[]{item.dayOfWeek, ex.exerciseId, ex.name, ex.muscleGroup, item.sets, item.reps});
        });

        btnRemoveRow.addActionListener(e -> {
            int row = draftTable.getSelectedRow();
            if (row < 0) return;
            int modelRow = draftTable.convertRowIndexToModel(row);
            draftItems.remove(modelRow);
            draftModel.removeRow(modelRow);
        });

        JButton btnSavePlan = createPrimaryButton("Save Custom Workout Plan", VectorIcon.Kind.CHECK);
        btnSavePlan.addActionListener(e -> {
            if (tfGoal.getText().trim().isEmpty() || draftItems.isEmpty()) {
                JOptionPane.showMessageDialog(dlg, "Please enter a plan title and add at least one exercise.");
                return;
            }
            WorkoutPlan custom = new WorkoutPlan();
            custom.userId = member.userId;
            custom.planType = "custom";
            custom.goal = tfGoal.getText().trim();
            custom.dateCreated = LocalDate.now();
            custom.exercises.addAll(draftItems);
            repo.saveWorkoutPlan(custom);
            onSaved.run();
            dlg.dispose();
        });

        JPanel south = new JPanel(new BorderLayout(0, 8));
        south.setBackground(BG_OBSIDIAN);
        south.setBorder(new EmptyBorder(0, 12, 12, 12));
        south.add(adder, BorderLayout.CENTER);
        JPanel saveBar = transparentPanel(new FlowLayout(FlowLayout.RIGHT, 12, 6));
        saveBar.add(btnSavePlan);
        south.add(saveBar, BorderLayout.SOUTH);

        dlg.add(top, BorderLayout.NORTH);
        dlg.add(wrapTableScrollPane(draftTable), BorderLayout.CENTER);
        dlg.add(south, BorderLayout.SOUTH);
        dlg.setVisible(true);
    }

}
