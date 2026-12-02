package ru.etu.mopis.ui.main;

import java.awt.BorderLayout;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;

import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.JToolBar;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;

import ru.etu.mopis.auth.Session;
import ru.etu.mopis.auth.SessionListener;
import ru.etu.mopis.fsm.ActionPreview;
import ru.etu.mopis.fsm.StateMachine;
import ru.etu.mopis.type.Obj;
import ru.etu.mopis.ui.AppContext;
import ru.etu.mopis.ui.audit.AuditPanel;
import ru.etu.mopis.ui.common.DialogService;
import ru.etu.mopis.ui.common.SwingDialogService;
import ru.etu.mopis.ui.common.UiText;
import ru.etu.mopis.ui.graph.StateGraphModel;
import ru.etu.mopis.ui.graph.StateGraphPanel;
import ru.etu.mopis.ui.login.LoginDialog;
import ru.etu.mopis.ui.objects.ObjectCardModel;
import ru.etu.mopis.ui.objects.ObjectCardPanel;
import ru.etu.mopis.ui.objects.ObjectEditorDialog;
import ru.etu.mopis.ui.objects.ObjectPresenter;
import ru.etu.mopis.ui.objects.ObjectRow;
import ru.etu.mopis.ui.objects.ObjectTableModel;
import ru.etu.mopis.ui.objects.ObjectView;
import ru.etu.mopis.ui.process.ProcessPanel;
import ru.etu.mopis.ui.process.ProcessPresenter;
import ru.etu.mopis.ui.process.ProcessView;
import ru.etu.mopis.ui.process.ProcessViewState;

/**
 * Главное окно: объекты, карточка, процесс, журнал, схема, меню и статус.
 *
 * <p>Содержит только компоновку и делегирование; бизнес-правила находятся в сервисах и
 * presenters. Все Swing-изменения выполняются на EDT.</p>
 */
public final class MainFrame extends JFrame implements MainView, ObjectView, ProcessView {

    private final AppContext context;
    private final DialogService dialogs;
    private final MainPresenter mainPresenter;
    private final ObjectPresenter objectPresenter;
    private final ProcessPresenter processPresenter;

    private final ObjectTableModel objectModel;
    private final JTable objectTable;
    private final JTextField searchField = new JTextField(16);
    private final ObjectCardPanel cardPanel = new ObjectCardPanel();
    private final ProcessPanel processPanel = new ProcessPanel();
    private final AuditPanel auditPanel;
    private final StateGraphPanel graphPanel = new StateGraphPanel();
    private final JTabbedPane tabs = new JTabbedPane();
    private final JLabel statusLabel = new JLabel("Готово");
    private final JLabel userLabel = new JLabel(UiText.NO_SESSION);

    private final JButton editButton = new JButton("Изменить");
    private final JButton deleteButton = new JButton("Удалить");

    private final SessionListener sessionListener;

    public MainFrame(AppContext context) {
        super("Процессы и объекты");
        this.context = context;
        this.dialogs = new SwingDialogService(this);
        this.objectModel = new ObjectTableModel(context);
        this.objectTable = new JTable(objectModel);
        this.auditPanel = new AuditPanel(context.memoryLog(), context.clock());
        this.mainPresenter = new MainPresenter(context, this);
        this.objectPresenter = new ObjectPresenter(context, this);
        this.processPresenter = new ProcessPresenter(context, this);
        this.sessionListener = new SessionListener() {
            @Override
            public void onSessionChanged(Session session) {
                onEdt(() -> {
                    mainPresenter.onSessionChanged(session);
                    processPresenter.refresh();
                    auditPanel.refresh();
                });
            }

            @Override
            public void onLogout() {
                onEdt(() -> {
                    mainPresenter.onLogout();
                    processPresenter.clear();
                    auditPanel.refresh();
                });
            }
        };
        context.sessions().addListener(sessionListener);
        buildUi();
        installActions();
        refreshAll();
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                exit();
            }
        });
        pack();
        setMinimumSize(new Dimension(900, 600));
        setLocationRelativeTo(null);
    }

    private void buildUi() {
        setJMenuBar(new MenuBar(this::openConfiguration, this::refreshAll,
                this::createObject, this::editObject, this::deleteObject,
                this::startProcess, this::switchUser, this::exit, this::about));

        JToolBar toolBar = new JToolBar();
        toolBar.setFloatable(false);
        toolBar.setName("main.toolbar");
        toolBar.add(button("Открыть конфигурацию", "main.open", this::openConfiguration));
        toolBar.add(button("Обновить", "main.refresh", this::refreshAll));
        toolBar.addSeparator();
        toolBar.add(button("Создать", "main.create", this::createObject));
        editButton.setName("main.edit");
        deleteButton.setName("main.delete");
        editButton.addActionListener(event -> editObject());
        deleteButton.addActionListener(event -> deleteObject());
        toolBar.add(editButton);
        toolBar.add(deleteButton);
        toolBar.addSeparator();
        toolBar.add(button("Запустить процесс", "main.start", this::startProcess));
        toolBar.add(button("Журнал", "main.audit", () -> tabs.setSelectedComponent(
                tabs.getComponentAt(2))));

        objectTable.setName("object.table");
        objectTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        objectTable.setFillsViewportHeight(true);
        objectTable.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) {
                selectionChanged();
            }
        });
        JPopupMenu objectMenu = new JPopupMenu();
        objectMenu.setName("object.menu");
        objectMenu.add(menuEntry("Создать", this::createObject));
        objectMenu.add(menuEntry("Изменить", this::editObject));
        objectMenu.add(menuEntry("Удалить", this::deleteObject));
        objectMenu.addSeparator();
        objectMenu.add(menuEntry("Запустить процесс", this::startProcess));
        objectMenu.add(menuEntry("Обновить", this::refreshAll));
        objectTable.setComponentPopupMenu(objectMenu);
        objectTable.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 2) {
                    showCardTab();
                }
            }

            @Override
            public void mousePressed(MouseEvent event) {
                selectPopupRow(event);
            }

            @Override
            public void mouseReleased(MouseEvent event) {
                selectPopupRow(event);
            }

            private void selectPopupRow(MouseEvent event) {
                if (!event.isPopupTrigger()) {
                    return;
                }
                int row = objectTable.rowAtPoint(event.getPoint());
                if (row >= 0) {
                    objectTable.setRowSelectionInterval(row, row);
                }
            }
        });

        searchField.setName("object.search");
        searchField.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            @Override
            public void insertUpdate(javax.swing.event.DocumentEvent event) {
                filterChanged();
            }

            @Override
            public void removeUpdate(javax.swing.event.DocumentEvent event) {
                filterChanged();
            }

            @Override
            public void changedUpdate(javax.swing.event.DocumentEvent event) {
                filterChanged();
            }
        });

        JPanel leftTop = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 4));
        leftTop.add(new JLabel("Поиск:"));
        leftTop.add(searchField);
        JPanel leftButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 4));
        leftButtons.add(button("Создать", "object.create", this::createObject));
        leftButtons.add(button("Изменить", "object.edit", this::editObject));
        leftButtons.add(button("Удалить", "object.delete", this::deleteObject));
        leftButtons.add(button("Дублировать", "object.duplicate", this::duplicateObject));
        leftButtons.add(button("Запустить", "object.start", this::startProcess));

        JPanel left = new JPanel(new BorderLayout(4, 4));
        left.setBorder(javax.swing.BorderFactory.createTitledBorder("Объекты"));
        JPanel leftHeader = new JPanel(new BorderLayout());
        leftHeader.add(leftTop, BorderLayout.NORTH);
        leftHeader.add(leftButtons, BorderLayout.SOUTH);
        left.add(leftHeader, BorderLayout.NORTH);
        left.add(new JScrollPane(objectTable), BorderLayout.CENTER);
        left.setMinimumSize(new Dimension(330, 200));

        tabs.setName("main.tabs");
        JPanel cardButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        cardButtons.add(button("Изменить", "object.card.edit", this::editObject));
        cardButtons.add(button("Запустить процесс", "object.card.start", this::startProcess));
        cardButtons.add(button("Показать в процессе", "object.card.process",
                () -> tabs.setSelectedIndex(1)));
        JPanel cardTab = new JPanel(new BorderLayout());
        cardTab.add(cardPanel, BorderLayout.CENTER);
        cardTab.add(cardButtons, BorderLayout.SOUTH);
        tabs.addTab("Объект", cardTab);
        tabs.addTab("Процесс", processPanel);
        tabs.addTab("Журнал", auditPanel);
        tabs.addTab("Схема", new JScrollPane(graphPanel));

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, left, tabs);
        split.setResizeWeight(0.32);
        split.setBorder(null);

        JPanel status = new JPanel(new BorderLayout());
        status.setName("main.status");
        statusLabel.setName("main.status.message");
        userLabel.setName("main.status.user");
        status.setBorder(javax.swing.BorderFactory.createEmptyBorder(3, 8, 3, 8));
        status.add(statusLabel, BorderLayout.CENTER);
        status.add(userLabel, BorderLayout.EAST);

        JPanel content = new JPanel(new BorderLayout());
        content.add(toolBar, BorderLayout.NORTH);
        content.add(split, BorderLayout.CENTER);
        content.add(status, BorderLayout.SOUTH);
        setContentPane(content);
        setPreferredSize(new Dimension(1180, 720));
    }

    private JButton button(String text, String name, Runnable action) {
        JButton button = new JButton(text);
        button.setName(name);
        button.getAccessibleContext().setAccessibleName(text);
        button.addActionListener(event -> action.run());
        return button;
    }

    private static JMenuItem menuEntry(String text, Runnable action) {
        JMenuItem menuEntry = new JMenuItem(text);
        menuEntry.addActionListener(event -> action.run());
        return menuEntry;
    }

    private void installActions() {
        processPanel.setStartHandler(() -> {
            processPresenter.startProcess();
            afterCommand();
        });
        processPanel.setExecuteHandler(actionId -> {
            processPresenter.execute(actionId);
            afterCommand();
        });
        graphPanel.setConditionHandler(this::showStatus);
    }

    private void filterChanged() {
        objectModel.setFilter(searchField.getText());
        updateButtons();
    }

    private void selectionChanged() {
        String id = selectedObjectId();
        if (id == null) {
            mainPresenter.selectObject(null);
            processPresenter.clear();
        } else {
            mainPresenter.selectObject(id);
            processPresenter.selectObject(id);
        }
        updateButtons();
    }

    /** Двойной клик по строке открывает карточку объекта. */
    private void showCardTab() {
        if (selectedObjectId() == null) {
            return;
        }
        tabs.setSelectedIndex(0);
        showStatus("Карточка объекта: " + selectedObjectId());
    }

    private String selectedObjectId() {
        int row = objectTable.getSelectedRow();
        if (row < 0 || row >= objectModel.getRowCount()) {
            return null;
        }
        return objectModel.rowAt(row).id();
    }

    private void updateButtons() {
        String id = selectedObjectId();
        boolean hasSelection = id != null;
        editButton.setEnabled(hasSelection);
        deleteButton.setEnabled(hasSelection && !(objectModel.findRow(id) != null
                && objectModel.findRow(id).running()));
    }

    private void refreshAll() {
        String keep = selectedObjectId();
        if (keep == null) {
            keep = mainPresenter.selectedObjectId().orElse(null);
        }
        mainPresenter.refresh();
        if (keep != null) {
            selectRow(keep);
            mainPresenter.selectObject(keep);
            processPresenter.selectObject(keep);
        } else {
            mainPresenter.selectObject(null);
            processPresenter.clear();
        }
        auditPanel.refresh();
        updateButtons();
    }

    /** Обновить всё после команды; выбор сохраняется. */
    private void afterCommand() {
        String keep = selectedObjectId();
        mainPresenter.refresh();
        if (keep != null) {
            selectRow(keep);
            mainPresenter.selectObject(keep);
        }
        processPresenter.refresh();
        auditPanel.refresh();
        updateButtons();
    }

    private void selectRow(String objectId) {
        for (int i = 0; i < objectModel.getRowCount(); i++) {
            if (objectModel.rowAt(i).id().equals(objectId)) {
                objectTable.setRowSelectionInterval(i, i);
                objectTable.scrollRectToVisible(objectTable.getCellRect(i, 0, true));
                return;
            }
        }
    }

    private void createObject() {
        ObjectEditorDialog dialog = new ObjectEditorDialog(this, context, null, null, null);
        dialog.setVisible(true);
        dialog.saved().ifPresent(this::afterObjectSaved);
    }

    private void editObject() {
        String id = selectedObjectId();
        if (id == null) {
            showStatus("Объект не выбран");
            return;
        }
        ObjectEditorDialog dialog = new ObjectEditorDialog(this, context, id, null, null);
        dialog.setVisible(true);
        dialog.saved().ifPresent(this::afterObjectSaved);
    }

    private void afterObjectSaved(Obj object) {
        objectPresenter.refresh();
        selectRow(object.id());
        mainPresenter.selectObject(object.id());
        processPresenter.selectObject(object.id());
        updateButtons();
    }

    private void duplicateObject() {
        String id = selectedObjectId();
        if (id == null) {
            showStatus("Объект не выбран");
            return;
        }
        Optional<String> newId = dialogs.promptText("Копирование объекта",
                "Новый id объекта:", id + "-copy");
        if (newId.isEmpty()) {
            return;
        }
        if (objectPresenter.duplicateObject(id, newId.get())) {
            afterCommand();
        }
    }

    private void deleteObject() {
        String id = selectedObjectId();
        if (id == null) {
            showStatus("Объект не выбран");
            return;
        }
        ObjectRow row = objectModel.findRow(id);
        if (row != null && row.running()) {
            showStatus("Нельзя удалить объект с запущенным процессом: " + id);
            return;
        }
        if (!dialogs.confirm("Удаление объекта", "Удалить объект " + id + "?")) {
            return;
        }
        if (objectPresenter.deleteObject(id)) {
            mainPresenter.selectObject(null);
            processPresenter.clear();
            afterCommand();
        }
    }

    private void startProcess() {
        if (selectedObjectId() == null) {
            showStatus("Объект не выбран");
            return;
        }
        processPresenter.startProcess();
        afterCommand();
    }

    private void switchUser() {
        context.sessions().logout();
        LoginDialog dialog = new LoginDialog(this, context);
        dialog.setVisible(true);
        if (dialog.authenticated()) {
            refreshAll();
            showStatus("Вход выполнен: " + UiText.userLabel(context.sessions().currentUser().orElse(null)));
        } else {
            showStatus("Вход не выполнен");
        }
    }

    private void openConfiguration() {
        JFileChooser chooser = new JFileChooser(context.configDir().toFile());
        chooser.setDialogTitle("Каталог конфигурации");
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path dir = chooser.getSelectedFile().toPath();
        if (hasRunningProcesses()
                && !dialogs.confirm("Открыть конфигурацию",
                "Запущенные процессы будут потеряны. Продолжить?")) {
            return;
        }
        Path logDirectory = context.auditPath() != null && context.auditPath().getParent() != null
                ? context.auditPath().getParent()
                : context.projectRoot().resolve("logs");
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        new SwingWorker<AppContext, Void>() {
            @Override
            protected AppContext doInBackground() {
                return AppContext.open(dir, context.projectRoot(),
                        AppContext.newAuditPath(logDirectory, context.clock()), context.clock());
            }

            @Override
            protected void done() {
                setCursor(Cursor.getDefaultCursor());
                AppContext fresh;
                try {
                    fresh = get();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (ExecutionException e) {
                    showConfigurationError(e.getCause() == null ? e : e.getCause());
                    return;
                } catch (RuntimeException e) {
                    showConfigurationError(e);
                    return;
                }
                try {
                    MainFrame frame = new MainFrame(fresh);
                    frame.setVisible(true);
                    closeCurrent();
                } catch (RuntimeException e) {
                    fresh.close();
                    showConfigurationError(e);
                }
            }
        }.execute();
    }

    private void showConfigurationError(Throwable error) {
        String message = error.getMessage();
        dialogs.showError("Конфигурация",
                message == null || message.isBlank() ? error.toString() : message);
    }

    private void about() {
        JOptionPane.showMessageDialog(this,
                "Приложение для работы с объектами и исполнения бизнес-процессов.\n"
                        + "Классы, состояния, действия и роли задаются конфигурацией.",
                "О программе", JOptionPane.INFORMATION_MESSAGE);
    }

    private void exit() {
        if (hasRunningProcesses()
                && !dialogs.confirm("Выход", "Запущенные процессы будут потеряны. Завершить работу?")) {
            return;
        }
        closeCurrent();
    }

    private boolean hasRunningProcesses() {
        return context.model().objects().all().stream()
                .anyMatch(object -> context.engine().instanceOf(object.id()).isPresent());
    }

    private void closeCurrent() {
        context.sessions().removeListener(sessionListener);
        dispose();
        context.close();
    }

    private static void onEdt(Runnable action) {
        if (SwingUtilities.isEventDispatchThread()) {
            action.run();
        } else {
            SwingUtilities.invokeLater(action);
        }
    }

    // ------------------------------------------------------------- MainView

    @Override
    public void showObjects(List<ObjectRow> rows) {
        String selected = selectedObjectId();
        objectModel.setRows(rows);
        if (selected != null) {
            selectRow(selected);
        }
        updateButtons();
    }

    @Override
    public void showCard(ObjectCardModel.Card card) {
        cardPanel.showCard(card);
    }

    @Override
    public void showStatus(String message) {
        statusLabel.setText(UiText.orDash(message));
    }

    @Override
    public void showUser(String label) {
        userLabel.setText(label);
        setTitle("Процессы и объекты — " + label);
    }

    // ----------------------------------------------------------- ObjectView

    @Override
    public void showObjectError(String message) {
        dialogs.showError("Объект", message);
    }

    // ---------------------------------------------------------- ProcessView

    @Override
    public void showProcess(ProcessViewState state, List<ActionPreview> actions) {
        processPanel.showProcess(state, actions);
        if (state == null) {
            graphPanel.setModel(null);
            return;
        }
        StateMachine machine = context.model().templates().forClass(state.classId()).orElse(null);
        if (machine == null) {
            graphPanel.setModel(null);
            return;
        }
        List<String> executable = actions.stream()
                .filter(ActionPreview::executable)
                .map(ActionPreview::actionId)
                .toList();
        graphPanel.setModel(StateGraphModel.build(machine, context.model().classes(),
                state.running() ? state.stateId() : null, executable));
    }

    @Override
    public void showProcessStatus(String message) {
        showStatus(message);
        processPanel.showProcessStatus(message);
    }

    @Override
    public void showProcessRejected(String reason) {
        showStatus("Отказ: " + reason);
        processPanel.showProcessRejected(reason);
    }

    @Override
    public void showProcessError(String title, String message) {
        showStatus("Ошибка: " + message);
        processPanel.showProcessError(title, message);
    }

    public AppContext context() {
        return context;
    }

    public ObjectTableModel objectModel() {
        return objectModel;
    }

    public void refreshForTests() {
        refreshAll();
    }
}
