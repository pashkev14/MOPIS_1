package ru.etu.mopis.configeditor;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JToolBar;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;

import ru.etu.mopis.configeditor.classes.ClassEditorPanel;
import ru.etu.mopis.configeditor.common.ConfigEditorDialogService;
import ru.etu.mopis.configeditor.draft.ConfigurationDraft;
import ru.etu.mopis.configeditor.objects.ObjectEditorPanel;
import ru.etu.mopis.configeditor.process.ProcessEditorPanel;
import ru.etu.mopis.configeditor.users.UserEditorPanel;
import ru.etu.mopis.configeditor.validate.DraftValidator;
import ru.etu.mopis.configeditor.validate.ValidationIssue;
import ru.etu.mopis.configeditor.validate.ValidationTableModel;

/**
 * Окно редактора конфигурации: меню, тулбар, четыре вкладки и панель проверки.
 *
 * <p>Окно только компонует и делегирует контроллеру и presenters вкладок; бизнес-правила
 * находятся в {@code configeditor.validate/yaml/draft}. Все изменения Swing — на EDT.</p>
 */
public final class ConfigEditorFrame extends JFrame implements ConfigEditorController.View {

    private final ConfigEditorDialogService dialogs;
    private final ConfigEditorController controller;
    private final DraftValidator validator = new DraftValidator();

    private final Path projectRoot;
    private final JTabbedPane tabs = new JTabbedPane();
    private final ValidationTableModel validationModel = new ValidationTableModel();
    private final JTable validationTable = new JTable(validationModel);
    private final JLabel statusLabel = new JLabel("Готово");
    private final JLabel dirtyLabel = new JLabel("");

    private ClassEditorPanel classesPanel;
    private ObjectEditorPanel objectsPanel;
    private UserEditorPanel usersPanel;
    private ProcessEditorPanel processPanel;

    public ConfigEditorFrame(Path projectRoot, ConfigEditorDialogService dialogs) {
        super("Редактор конфигурации");
        this.projectRoot = projectRoot.toAbsolutePath().normalize();
        this.dialogs = dialogs;
        this.controller = new ConfigEditorController(new ConfigurationDraftService(), validator, this);
        buildUi();
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                requestClose();
            }
        });
        controller.newDraft();
        pack();
        setMinimumSize(new java.awt.Dimension(1000, 640));
        setLocationRelativeTo(null);
    }

    /** Открыть конфигурацию из каталога (используется launcher'ом и меню). */
    public void openConfiguration(Path configDir) {
        if (!controller.confirmClose(this::confirmDiscard)) {
            return;
        }
        controller.open(configDir);
    }

    private void buildUi() {
        setJMenuBar(buildMenu());
        add(buildToolBar(), BorderLayout.NORTH);
        add(buildCenter(), BorderLayout.CENTER);
        add(buildStatus(), BorderLayout.SOUTH);
    }

    private JMenuBar buildMenu() {
        JMenuBar bar = new JMenuBar();
        bar.setName("editor.menu");

        JMenu file = new JMenu("Файл");
        file.setMnemonic(java.awt.event.KeyEvent.VK_F);
        file.add(menuItem("Новый", KeyStroke.getKeyStroke("control N"), this::newConfiguration));
        file.add(menuItem("Открыть…", KeyStroke.getKeyStroke("control O"), this::chooseOpen));
        file.add(menuItem("Сохранить", KeyStroke.getKeyStroke("control S"), this::save));
        file.add(menuItem("Сохранить как…", KeyStroke.getKeyStroke("control shift S"),
                this::saveAs));
        file.addSeparator();
        file.add(menuItem("Выход", KeyStroke.getKeyStroke("control Q"), this::requestClose));
        bar.add(file);

        JMenu check = new JMenu("Проверка");
        check.setMnemonic(java.awt.event.KeyEvent.VK_P);
        check.add(menuItem("Проверить", KeyStroke.getKeyStroke("F7"), this::validateNow));
        bar.add(check);

        JMenu help = new JMenu("Справка");
        help.setMnemonic(java.awt.event.KeyEvent.VK_S);
        help.add(menuItem("О редакторе", KeyStroke.getKeyStroke("F1"), () ->
                dialogs.showInfo("О редакторе",
                        "Редактор конфигурации процессов. Сохранение атомарное: staging, "
                                + "проверка загрузчиком, backup и замена четырёх файлов.")));
        bar.add(help);
        return bar;
    }

    private JToolBar buildToolBar() {
        JToolBar toolbar = new JToolBar();
        toolbar.setFloatable(false);
        toolbar.setName("editor.toolbar");
        toolbar.add(toolButton("Новый", "editor.new", this::newConfiguration));
        toolbar.add(toolButton("Открыть", "editor.open", this::chooseOpen));
        toolbar.add(toolButton("Сохранить", "editor.save", this::save));
        toolbar.add(toolButton("Сохранить как", "editor.saveAs", this::saveAs));
        toolbar.addSeparator();
        toolbar.add(toolButton("Проверить", "editor.validate", this::validateNow));
        return toolbar;
    }

    private Component buildCenter() {
        tabs.setName("editor.tabs");
        classesPanel = new ClassEditorPanel(this::onDirty);
        objectsPanel = new ObjectEditorPanel(this::onDirty);
        usersPanel = new UserEditorPanel(this::onDirty);
        processPanel = new ProcessEditorPanel(this::onDirty);
        tabs.addTab("Классы", classesPanel);
        tabs.addTab("Объекты", objectsPanel);
        tabs.addTab("Пользователи", usersPanel);
        tabs.addTab("Процесс", processPanel);

        validationTable.setName("editor.validation");
        validationTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        validationTable.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent event) {
                if (event.getClickCount() == 2) {
                    goToIssue();
                }
            }
        });
        JPanel validationPanel = new JPanel(new BorderLayout());
        validationPanel.setBorder(BorderFactory.createTitledBorder("Панель проверки"));
        validationPanel.add(new JScrollPane(validationTable), BorderLayout.CENTER);
        validationPanel.setMinimumSize(new java.awt.Dimension(200, 120));

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, tabs, validationPanel);
        split.setResizeWeight(0.78);
        return split;
    }

    private Component buildStatus() {
        JPanel status = new JPanel(new BorderLayout());
        status.setName("editor.status");
        status.add(statusLabel, BorderLayout.CENTER);
        dirtyLabel.setName("editor.dirty");
        status.add(dirtyLabel, BorderLayout.EAST);
        return status;
    }

    private JMenuItem menuItem(String title, KeyStroke accelerator, Runnable action) {
        JMenuItem menuEntry = new JMenuItem(title);
        menuEntry.setAccelerator(accelerator);
        menuEntry.addActionListener(event -> action.run());
        return menuEntry;
    }

    private JButton toolButton(String title, String name, Runnable action) {
        JButton button = new JButton(title);
        button.setName(name);
        button.addActionListener(event -> action.run());
        return button;
    }

    // ------------------------------------------------------------------ actions

    public void newConfiguration() {
        if (!controller.confirmClose(this::confirmDiscard)) {
            return;
        }
        controller.newDraft();
        refreshDirty();
    }

    private void chooseOpen() {
        if (!controller.confirmClose(this::confirmDiscard)) {
            return;
        }
        Optional<Path> selected = dialogs.chooseDirectory("Открыть конфигурацию",
                controller.directory().orElse(projectRoot.resolve("config")));
        selected.ifPresent(controller::open);
        refreshDirty();
    }

    public boolean save() {
        if (controller.directory().isEmpty()) {
            return saveAs();
        }
        ConfigurationDraftService.SaveResult result = controller.save(projectRoot);
        if (result.saved() && result.hasWarnings()
                && !dialogs.confirm("Предупреждения",
                "Конфигурация сохранена, но есть предупреждения. Продолжить работу?")) {
            return true;
        }
        return result.saved();
    }

    private boolean saveAs() {
        Optional<Path> selected = dialogs.chooseDirectory("Сохранить конфигурацию как",
                controller.directory().orElse(projectRoot.resolve("config")));
        if (selected.isEmpty()) {
            return false;
        }
        ConfigurationDraftService.SaveResult result = controller.saveAs(selected.get(), projectRoot);
        refreshDirty();
        return result.saved();
    }

    public List<ValidationIssue> validateNow() {
        List<ValidationIssue> issues = controller.validate();
        refreshDirty();
        return issues;
    }

    private void requestClose() {
        if (controller.confirmClose(this::confirmDiscard)) {
            dispose();
        }
    }

    private boolean confirmDiscard() {
        return dialogs.confirm("Несохранённые изменения",
                "В конфигурации есть несохранённые изменения. Закрыть без сохранения?");
    }

    private void onDirty() {
        controller.markDirty();
        refreshDirty();
    }

    private void refreshDirty() {
        dirtyLabel.setText(controller.isDirty() ? "изменено *" : "");
    }

    private void goToIssue() {
        int row = validationTable.getSelectedRow();
        if (row < 0 || row >= validationModel.getRowCount()) {
            return;
        }
        ValidationIssue issue = validationModel.issueAt(row);
        int index = tabs.indexOfTab(issue.tab().label());
        if (index >= 0) {
            tabs.setSelectedIndex(index);
        }
    }

    // ------------------------------------------------------------------ controller view

    @Override
    public void showDraft(ConfigurationDraft draft) {
        classesPanel.bind(draft);
        objectsPanel.bind(draft);
        usersPanel.bind(draft);
        processPanel.bind(draft);
        refreshDirty();
    }

    @Override
    public void showIssues(List<ValidationIssue> issues) {
        validationModel.setIssues(issues);
        statusLabel.setText("Ошибок: " + validationModel.errorCount()
                + ", предупреждений: " + validationModel.warningCount());
    }

    @Override
    public void showStatus(String message) {
        statusLabel.setText(message);
    }

    @Override
    public void showError(String message) {
        dialogs.showError("Ошибка", message);
    }

    @Override
    public void setDirty(boolean dirty) {
        dirtyLabel.setText(dirty ? "изменено *" : "");
    }

    @Override
    public void setDirectory(Path directory) {
        setTitle(directory == null
                ? "Редактор конфигурации"
                : "Редактор конфигурации — " + directory);
    }

    /** Доступ к контроллеру для smoke-тестов и меню. */
    public ConfigEditorController controller() {
        return controller;
    }
}
