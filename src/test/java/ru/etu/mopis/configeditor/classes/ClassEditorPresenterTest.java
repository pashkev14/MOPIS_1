package ru.etu.mopis.configeditor.classes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.configeditor.draft.ConfigurationDraft;
import ru.etu.mopis.configeditor.draft.DraftGraph;
import ru.etu.mopis.configeditor.draft.ParamDraft;
import ru.etu.mopis.configeditor.support.DraftFixtures;
import ru.etu.mopis.type.ParamType;

@DisplayName("E7: presenter классов")
class ClassEditorPresenterTest {

    private ConfigurationDraft draft;
    private FakeView view;
    private ClassEditorPresenter presenter;
    private int changeCount;

    @BeforeEach
    void setUp() {
        draft = DraftFixtures.minimal();
        view = new FakeView();
        changeCount = 0;
        presenter = new ClassEditorPresenter(draft, view, () -> changeCount++);
        presenter.refresh();
    }

    @Test
    @DisplayName("E7: список классов и параметры с происхождением")
    void showsClassesAndOrigins() {
        assertEquals(2, view.classes.size());

        presenter.select("derived");
        ClassEditorPresenter.ParamRow code = view.params.stream()
                .filter(row -> row.id().equals("code")).findFirst().orElseThrow();
        assertEquals(DraftGraph.Origin.INHERITED, code.origin());
        assertFalse(code.editableType());

        ClassEditorPresenter.ParamRow weight = view.params.stream()
                .filter(row -> row.id().equals("weight")).findFirst().orElseThrow();
        assertEquals(DraftGraph.Origin.OVERRIDDEN, weight.origin());
        assertTrue(weight.editableType());
    }

    @Test
    @DisplayName("E7: добавление и удаление класса")
    void addAndRemoveClass() {
        assertTrue(presenter.addClass("extra", "Дополнительный").ok());
        assertTrue(draft.findClass("extra").isPresent());
        assertEquals(1, changeCount);

        assertTrue(presenter.removeClass("extra").ok());
        assertTrue(draft.findClass("extra").isEmpty());
    }

    @Test
    @DisplayName("E7: занятый id класса отклоняется")
    void duplicateClassIdRejected() {
        ClassEditorPresenter.Result result = presenter.addClass("base", "Дубль");

        assertFalse(result.ok());
        assertTrue(view.error.contains("уже существует"));
    }

    @Test
    @DisplayName("E7: используемый класс удалить нельзя")
    void classInUseCannotBeRemoved() {
        ClassEditorPresenter.Result result = presenter.removeClass("base");

        assertFalse(result.ok());
        assertTrue(result.message().contains("родитель класса"));
        assertTrue(draft.findClass("base").isPresent());
    }

    @Test
    @DisplayName("E7: цикл наследования отклоняется")
    void cycleRejected() {
        ClassEditorPresenter.Result result = presenter.setParent("base", "derived");

        assertFalse(result.ok());
        assertTrue(result.message().contains("потомок"));
        assertTrue(draft.findClass("base").orElseThrow().getParentId().isEmpty());
    }

    @Test
    @DisplayName("E7: кандидаты в родители исключают себя и потомков")
    void parentCandidatesExcludeCycle() {
        List<ClassEditorPresenter.ClassRow> candidates = presenter.parentCandidates("base");

        assertTrue(candidates.isEmpty());
        assertEquals(1, presenter.parentCandidates("derived").size());
    }

    @Test
    @DisplayName("E7: унаследованный параметр нельзя удалить")
    void inheritedParameterCannotBeRemoved() {
        ClassEditorPresenter.Result result = presenter.removeParameter("derived", "code");

        assertFalse(result.ok());
        assertTrue(result.message().contains("унаследованный"));
    }

    @Test
    @DisplayName("E7: переопределение копирует тип и запрещает повтор")
    void overrideParameter() {
        ClassEditorPresenter.Result first = presenter.overrideParameter("derived", "code");
        assertTrue(first.ok());
        ParamDraft own = draft.findClass("derived").orElseThrow().param("code").orElseThrow();
        assertEquals("string", own.getType());

        assertFalse(presenter.overrideParameter("derived", "code").ok());
    }

    @Test
    @DisplayName("E7: добавление и замена собственного параметра")
    void addAndPutParameter() {
        assertTrue(presenter.addParameter("base",
                DraftFixtures.param("count", "Счётчик", ParamType.INTEGER)).ok());
        assertEquals(3, draft.findClass("base").orElseThrow().getParameters().size());

        ParamDraft changed = DraftFixtures.param("count", "Новый счётчик", ParamType.INTEGER);
        changed.setMin("0");
        assertTrue(presenter.putParameter("base", changed).ok());
        assertEquals("Новый счётчик", draft.findClass("base").orElseThrow()
                .param("count").orElseThrow().getTitle());
    }

    @Test
    @DisplayName("E7: min больше max даёт предупреждение")
    void boundsWarning() {
        ParamDraft param = DraftFixtures.param("x", "X", ParamType.DECIMAL);
        param.setMin("5");
        param.setMax("1");

        assertTrue(presenter.paramWarnings(param).contains("min больше max"));
    }

    @Test
    @DisplayName("E7: у строкового параметра границы не применяются")
    void stringBoundsWarning() {
        ParamDraft param = DraftFixtures.param("s", "S", ParamType.STRING);
        param.setMin("0");

        assertTrue(presenter.paramWarnings(param).getFirst().contains("границы не применяются"));
    }

    @Test
    @DisplayName("E7: действующие параметры класса доступны вкладке объектов")
    void effectiveParamsForObjectTab() {
        assertEquals(List.of("code", "weight"), new ArrayList<>(presenter.effectiveParams("derived").keySet()));
    }

    @Test
    @DisplayName("E7: editable возвращает собственное или унаследованное описание")
    void editableResolvesOwnAndInherited() {
        assertEquals("weight", presenter.editable("derived", "weight").orElseThrow().getId());
        assertEquals("code", presenter.editable("derived", "code").orElseThrow().getId());
        assertTrue(presenter.editable("derived", "missing").isEmpty());
    }

    @Test
    @DisplayName("E7: неизвестный класс не ломает presenter")
    void unknownClassIsReported() {
        assertFalse(presenter.removeClass("ghost").ok());
        assertFalse(presenter.addParameter("ghost", DraftFixtures.param("p", "P", ParamType.STRING)).ok());
        assertTrue(presenter.params("ghost").isEmpty());
    }

    @Test
    @DisplayName("E7: добавление параметра без id отклоняется")
    void parameterWithoutIdRejected() {
        assertFalse(presenter.addParameter("base", new ParamDraft()).ok());
        assertTrue(view.error.contains("id"));
    }

    @Test
    @DisplayName("E7: новый параметр создаётся строковым")
    void newParamDefaultsToString() {
        assertEquals("string", presenter.newParam("p", "P").getType());
    }

    private static final class FakeView implements ClassEditorPresenter.View {
        private List<ClassEditorPresenter.ClassRow> classes = List.of();
        private List<ClassEditorPresenter.ParamRow> params = List.of();
        private String message = "";
        private String error = "";

        @Override
        public void showClasses(List<ClassEditorPresenter.ClassRow> rows) {
            classes = rows;
        }

        @Override
        public void showParams(String classId, List<ClassEditorPresenter.ParamRow> rows) {
            params = rows;
        }

        @Override
        public void showMessage(String message) {
            this.message = message;
        }

        @Override
        public void showError(String message) {
            this.error = message;
        }
    }
}
