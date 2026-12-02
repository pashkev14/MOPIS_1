package ru.etu.mopis.configeditor.classes;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import ru.etu.mopis.configeditor.draft.ClassDraft;
import ru.etu.mopis.configeditor.draft.ConfigurationDraft;
import ru.etu.mopis.configeditor.draft.DraftGraph;
import ru.etu.mopis.configeditor.draft.ParamDraft;
import ru.etu.mopis.configeditor.validate.DraftValidator;
import ru.etu.mopis.configeditor.validate.ValidationIssue;
import ru.etu.mopis.configeditor.validate.ValidationIssue.Tab;
import ru.etu.mopis.type.ParamType;

/**
 * Логика вкладки «Классы и параметры»: дерево классов, собственные параметры,
 * переопределение и запрет опасных операций (цикл, удаление унаследованного).
 *
 * <p>Presenter не зависит от Swing: вьюха получает готовые строки и сообщения,
 * а все изменения идут в {@link ConfigurationDraft}.</p>
 */
public final class ClassEditorPresenter {

    /** Строка списка классов. */
    public record ClassRow(String id, String title, String parentId, int ownParams) {
    }

    /** Строка таблицы действующих параметров класса. */
    public record ParamRow(String id,
                           String title,
                           String type,
                           String min,
                           String max,
                           String defaultText,
                           boolean hasDefault,
                           DraftGraph.Origin origin,
                           String declaredIn,
                           boolean editableType) {

        public boolean inherited() {
            return origin == DraftGraph.Origin.INHERITED;
        }
    }

    /** Результат операции: успех, сообщение и замечания. */
    public record Result(boolean ok, String message, List<ValidationIssue> issues) {

        static Result ok(String message) {
            return new Result(true, message, List.of());
        }

        static Result fail(String message) {
            return new Result(false, message,
                    List.of(ValidationIssue.error(Tab.CLASSES, "", "", message)));
        }
    }

    /** Представление вкладки; в тестах — фейк. */
    public interface View {
        void showClasses(List<ClassRow> rows);

        void showParams(String classId, List<ParamRow> rows);

        void showMessage(String message);

        void showError(String message);
    }

    private final ConfigurationDraft draft;
    private final View view;
    private final Runnable onChange;
    private String selectedClassId;

    public ClassEditorPresenter(ConfigurationDraft draft, View view, Runnable onChange) {
        this.draft = Objects.requireNonNull(draft, "draft");
        this.view = Objects.requireNonNull(view, "view");
        this.onChange = onChange == null ? () -> { } : onChange;
    }

    /** Перечитать дерево и таблицу параметров. */
    public void refresh() {
        view.showClasses(classes());
        if (selectedClassId != null) {
            view.showParams(selectedClassId, params(selectedClassId));
        }
    }

    public List<ClassRow> classes() {
        List<ClassRow> rows = new ArrayList<>();
        for (ClassDraft classDraft : draft.getClasses()) {
            rows.add(new ClassRow(classDraft.getId(), classDraft.getTitle(),
                    classDraft.getParentId().orElse(null), classDraft.getParameters().size()));
        }
        return List.copyOf(rows);
    }

    public Optional<String> selectedClassId() {
        return Optional.ofNullable(selectedClassId);
    }

    public void select(String classId) {
        selectedClassId = classId;
        if (classId == null) {
            view.showParams(null, List.of());
            return;
        }
        view.showParams(classId, params(classId));
    }

    /** Действующие параметры класса с происхождением. */
    public List<ParamRow> params(String classId) {
        DraftGraph graph = new DraftGraph(draft.getClasses());
        List<ParamRow> rows = new ArrayList<>();
        for (Map.Entry<String, DraftGraph.EffectiveParam> entry : graph.effective(classId).entrySet()) {
            DraftGraph.EffectiveParam effective = entry.getValue();
            ParamDraft param = effective.param();
            rows.add(new ParamRow(param.getId(), param.getTitle(), param.getType(),
                    param.getMin(), param.getMax(), defaultText(param), param.isHasDefault(),
                    effective.origin(), effective.declaredIn(),
                    effective.origin() != DraftGraph.Origin.INHERITED));
        }
        return List.copyOf(rows);
    }

    private static String defaultText(ParamDraft param) {
        if (!param.isHasDefault()) {
            return "—";
        }
        Object value = param.getDefaultValue();
        return value == null ? "null" : String.valueOf(value);
    }

    /** Классы, допустимые как родитель: без себя и своих потомков. */
    public List<ClassRow> parentCandidates(String classId) {
        DraftGraph graph = new DraftGraph(draft.getClasses());
        List<ClassRow> rows = new ArrayList<>();
        for (ClassDraft classDraft : graph.parentCandidates(classId)) {
            rows.add(new ClassRow(classDraft.getId(), classDraft.getTitle(),
                    classDraft.getParentId().orElse(null), classDraft.getParameters().size()));
        }
        return List.copyOf(rows);
    }

    public Result addClass(String id, String title) {
        String classId = id == null ? "" : id.trim();
        if (classId.isEmpty()) {
            return fail("не задан id класса");
        }
        if (draft.findClass(classId).isPresent()) {
            return fail("класс уже существует: " + classId);
        }
        draft.getClasses().add(new ClassDraft(classId, title == null ? classId : title.trim(), null));
        selectedClassId = classId;
        changed("Класс добавлен: " + classId);
        return Result.ok("Класс добавлен: " + classId);
    }

    public Result removeClass(String classId) {
        Optional<ClassDraft> found = draft.findClass(classId);
        if (found.isEmpty()) {
            return fail("класс не найден: " + classId);
        }
        List<String> references = referencesToClass(classId);
        if (!references.isEmpty()) {
            return fail("нельзя удалить класс '" + classId + "': он используется ("
                    + String.join(", ", references) + ")");
        }
        draft.getClasses().remove(found.get());
        if (Objects.equals(selectedClassId, classId)) {
            selectedClassId = draft.getClasses().isEmpty()
                    ? null : draft.getClasses().getFirst().getId();
        }
        changed("Класс удалён: " + classId);
        return Result.ok("Класс удалён: " + classId);
    }

    private List<String> referencesToClass(String classId) {
        List<String> references = new ArrayList<>();
        for (ClassDraft classDraft : draft.getClasses()) {
            if (classDraft.getParentId().filter(classId::equals).isPresent()) {
                references.add("родитель класса " + classDraft.getId());
            }
        }
        for (var object : draft.getObjects()) {
            if (classId.equals(object.getClassId())) {
                references.add("объект " + object.getId());
            }
        }
        if (classId.equals(draft.getProcess().getClassId())) {
            references.add("шаблон процесса");
        }
        for (var predicate : draft.getProcess().getPredicates()) {
            if (predicate.getClassId().filter(classId::equals).isPresent()) {
                references.add("предикат " + predicate.getId());
            }
        }
        return references;
    }

    /** Назначить родителя; цикл и неизвестный родитель отклоняются. */
    public Result setParent(String classId, String parentId) {
        Optional<ClassDraft> found = draft.findClass(classId);
        if (found.isEmpty()) {
            return fail("класс не найден: " + classId);
        }
        if (parentId != null && !parentId.isBlank()) {
            if (draft.findClass(parentId).isEmpty()) {
                return fail("неизвестный родительский класс: " + parentId);
            }
            DraftGraph graph = new DraftGraph(draft.getClasses());
            if (graph.wouldCreateCycle(classId, parentId)) {
                return fail("нельзя назначить родителем класс-потомок: " + parentId);
            }
        }
        found.get().setParentId(parentId);
        changed("Родитель класса " + classId + " изменён");
        return Result.ok("Родитель изменён");
    }

    /** Добавить собственный параметр. */
    public Result addParameter(String classId, ParamDraft param) {
        Optional<ClassDraft> found = draft.findClass(classId);
        if (found.isEmpty()) {
            return fail("класс не найден: " + classId);
        }
        Objects.requireNonNull(param, "param");
        if (param.getId().isBlank()) {
            return fail("не задан id параметра");
        }
        if (found.get().param(param.getId()).isPresent()) {
            return fail("параметр уже объявлен в классе: " + param.getId());
        }
        found.get().addParameter(param);
        changed("Параметр добавлен: " + param.getId());
        return Result.ok("Параметр добавлен: " + param.getId());
    }

    /**
     * Переопределить унаследованный параметр: создаётся собственное описание с тем же id,
     * тип копируется и в редакторе становится read-only.
     */
    public Result overrideParameter(String classId, String paramId) {
        Optional<ClassDraft> found = draft.findClass(classId);
        if (found.isEmpty()) {
            return fail("класс не найден: " + classId);
        }
        if (found.get().param(paramId).isPresent()) {
            return fail("параметр уже переопределён: " + paramId);
        }
        DraftGraph graph = new DraftGraph(draft.getClasses());
        DraftGraph.EffectiveParam inherited = graph.effective(classId).get(paramId);
        if (inherited == null) {
            return fail("унаследованный параметр не найден: " + paramId);
        }
        ParamDraft copy = new ParamDraft(paramId, inherited.param().getTitle(),
                inherited.param().getType());
        copy.setMin(inherited.param().getMin());
        copy.setMax(inherited.param().getMax());
        if (inherited.param().isHasDefault()) {
            copy.withDefault(inherited.param().getDefaultValue());
        }
        found.get().addParameter(copy);
        changed("Параметр переопределён: " + paramId);
        return Result.ok("Параметр переопределён: " + paramId);
    }

    /** Заменить собственное описание параметра (id не меняется). */
    public Result putParameter(String classId, ParamDraft param) {
        Optional<ClassDraft> found = draft.findClass(classId);
        if (found.isEmpty()) {
            return fail("класс не найден: " + classId);
        }
        Optional<ParamDraft> existing = found.get().param(param.getId());
        if (existing.isEmpty()) {
            return fail("собственный параметр не найден: " + param.getId());
        }
        int index = found.get().getParameters().indexOf(existing.get());
        found.get().getParameters().set(index, param);
        changed("Параметр изменён: " + param.getId());
        return Result.ok("Параметр изменён");
    }

    /** Удалить можно только собственный параметр. */
    public Result removeParameter(String classId, String paramId) {
        Optional<ClassDraft> found = draft.findClass(classId);
        if (found.isEmpty()) {
            return fail("класс не найден: " + classId);
        }
        if (found.get().param(paramId).isEmpty()) {
            return fail("нельзя удалить унаследованный параметр: " + paramId
                    + " (переопределите его или измените родителя)");
        }
        found.get().removeParameter(paramId);
        changed("Параметр удалён: " + paramId);
        return Result.ok("Параметр удалён: " + paramId);
    }

    /** Проверка границ и типа без записи: используется редактором параметра. */
    public List<String> paramWarnings(ParamDraft param) {
        List<String> warnings = new ArrayList<>();
        ParamType type = param.resolvedType().orElse(null);
        if (type == null) {
            warnings.add("неизвестный тип: " + param.getType());
            return warnings;
        }
        if (!type.isNumeric() && (param.getMin() != null || param.getMax() != null)) {
            warnings.add("у строкового параметра границы не применяются");
        }
        if (param.parsedMin().isPresent() && param.parsedMax().isPresent()
                && param.parsedMin().get().compareTo(param.parsedMax().get()) > 0) {
            warnings.add("min больше max");
        }
        return warnings;
    }

    /** Замечания валидатора, относящиеся к вкладке классов. */
    public List<ValidationIssue> issues() {
        return new DraftValidator().validate(draft).stream()
                .filter(issue -> issue.tab() == Tab.CLASSES)
                .toList();
    }

    /** Шаблон нового параметра с типом по умолчанию. */
    public ParamDraft newParam(String id, String title) {
        return new ParamDraft(id, title, ParamType.STRING.wireName());
    }

    /** Копия действующего параметра для диалога редактирования. */
    public Optional<ParamDraft> editable(String classId, String paramId) {
        Optional<ClassDraft> found = draft.findClass(classId);
        if (found.isPresent()) {
            Optional<ParamDraft> own = found.get().param(paramId);
            if (own.isPresent()) {
                return own;
            }
        }
        DraftGraph graph = new DraftGraph(draft.getClasses());
        DraftGraph.EffectiveParam effective = graph.effective(classId).get(paramId);
        return Optional.ofNullable(effective == null ? null : effective.param());
    }

    /** Упорядоченная карта «id параметра → описание» для вкладки объектов. */
    public Map<String, ParamDraft> effectiveParams(String classId) {
        Map<String, ParamDraft> result = new LinkedHashMap<>();
        DraftGraph graph = new DraftGraph(draft.getClasses());
        graph.effective(classId).forEach((id, effective) -> result.put(id, effective.param()));
        return result;
    }

    private Result fail(String message) {
        view.showError(message);
        return Result.fail(message);
    }

    private void changed(String message) {
        onChange.run();
        view.showMessage(message);
        refresh();
    }
}
