package codequest.screens;

import codequest.Main;
import codequest.data.CampaignData.ClassInfo;
import codequest.data.JoinCode;
import codequest.data.ProfessorData;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.utils.Align;

import java.util.List;

/**
 * Class management: the class list with add and drop for students, plus renaming the
 * class and deleting it (which also removes its lessons, tests and student results for them).
 */
public class ProfessorClassManagementScreen extends ProfessorScreen {

    /** The roster's window: the rows scroll inside it, between the count line and the class details. */
    private static final float LIST_X = 84;
    private static final float LIST_Y = 292;
    private static final float LIST_W = 1760;
    private static final float LIST_H = 476;
    private static final float ROW_STEP = 55;

    private ScrollPane roster;
    private ScrollPane.ScrollPaneStyle rosterStyle;

    private final ProfessorData data = new ProfessorData();
    private ClassInfo cls;
    private final TextField addField;
    private final TextField nameField;
    private final TextField courseField;
    private final TextField subjectField;
    private final TextField termField;
    private boolean ended;
    private final int base;
    private long dropArmed = -1;
    private boolean codeArmed;
    private boolean deleteArmed;
    private volatile ProfessorData.Closure closure = new ProfessorData.Closure(java.util.Set.of(), false);

    /** The class as it is now, shared with the Back button so the section screen opens with the saved changes. */
    private final ClassInfo[] current;

    public ProfessorClassManagementScreen(Main game, String username, ClassInfo cls) {
        this(game, username, new ClassInfo[] { cls });
    }

    private ProfessorClassManagementScreen(Main game, String username, ClassInfo[] box) {
        super(game, username, "Class management  -  " + box[0].sectionName(),
                () -> game.setScreen(new ProfessorSectionScreen(game, username, box[0])));
        this.current = box;
        this.cls = box[0];

        card(60, 140, 1800, 880);
        addField = textField("Search name, username or student no.", false, 90, 165, 700, 64);
        solidButton("Add student", 810, 165, 280, 64, GOOD, this::add);
        attachSuggest(addField, 90, 233, 700,
                typed -> data.searchStudents(typed).stream().map(h -> new Suggestion<>(h.title(), h.detail(),
                        inClass.contains(h.username().toLowerCase()), h)).toList(),
                ProfessorData.StudentHit::username, hit -> { });

        // class details sit under the roster; the certificate periods and the danger zone are on the lines below them
        rect(90, 776, 1740, 3, new Color(1f, 1f, 1f, 0.12f));
        text("Class details", 90, 784, 400, 34, 1.7f, AMBER, Align.left);
        this.ended = cls.ended();
        nameField = textField("Section", false, 90, 824, 260, 56);
        nameField.setText(cls.sectionName());
        courseField = textField("Course code", false, 368, 824, 150, 56);
        courseField.setText(cls.courseCode());
        subjectField = textField("Subject name", false, 536, 824, 380, 56);
        subjectField.setText(cls.subject() == null ? "" : cls.subject());
        termField = textField("Term", false, 934, 824, 300, 56);
        termField.setText(cls.term() == null ? "" : cls.term());
        solidButton("Save", 1252, 824, 120, 56, GOOD, this::saveDetails);
        base = mark();
        load("Loading the class...", () -> {
            closure = data.closure(cls.id());
            return data.roster(cls.id());
        }, students -> rebuild(students));
        if (cls.joinCode() == null || cls.joinCode().isBlank()) {
            // a class opened from somewhere that did not load the code: ask for it
            long classId = cls.id();
            load("Loading the join code...", () -> data.joinCode(classId), code -> {
                setCls(this.cls.withJoinCode(code));
                refresh();
            });
        }
    }

    /** The join code: what students type to enroll themselves, with Copy and a new code if it was shared too widely. */
    private void drawJoinCode() {
        text("Join code", 1110, 148, 720, 26, 1.1f, MUTED, Align.left,
                PixelFonts.Face.SANS);
        boolean has = cls.joinCode() != null && !cls.joinCode().isBlank();
        text(has ? JoinCode.display(cls.joinCode()) : "...", 1110, 176, 330, 60, 3.2f, new Color(1f, 0.82f, 0.3f, 1f), Align.left,
                PixelFonts.Face.MONO);
        if (!has) {
            return;
        }
        solidButton("Copy", 1450, 172, 150, 56, new Color(0.2f, 0.42f, 0.78f, 1f), () -> {
            com.badlogic.gdx.Gdx.app.getClipboard().setContents(JoinCode.display(cls.joinCode()));
            toast("Join code copied: " + JoinCode.display(cls.joinCode()), true);
        });
        solidButton(codeArmed ? "Sure?" : "New code", 1610, 172, 220, 56,
                codeArmed ? new Color(0.7f, 0.15f, 0.15f, 1f) : BUTTON, this::newCode);
    }

    private void newCode() {
        if (!codeArmed) {
            codeArmed = true;
            toast("A new code replaces the old one.",
                    true);
            refresh();
            return;
        }
        codeArmed = false;
        load("Making a new code...", () -> data.regenerateJoinCode(cls.id()), code -> {
            if (code == null) {
                showError("Could not make a new code", "Check your connection. The old code still works.");
                refresh();
                return;
            }
            setCls(cls.withJoinCode(code));
            refresh();
            toast("New join code: " + JoinCode.display(code), true);
        });
    }

    private void refresh() {
        load("Updating...", () -> {
            closure = data.closure(cls.id());
            return data.roster(cls.id());
        }, this::rebuild);
    }

    /** Usernames already in the class (lower case): the search shows them as added. */
    private volatile java.util.Set<String> inClass = java.util.Set.of();

    private void rebuild(List<ProfessorData.Student> students) {
        inClass = students.stream().map(st -> st.username().toLowerCase()).collect(java.util.stream.Collectors.toSet());
        float scrolled = roster == null ? 0 : roster.getScrollY(); // a rebuild (drop, save) must not jump back to the top
        roster = null;
        clearFrom(base);
        drawJoinCode();
        text(students.size() + (students.size() == 1 ? " student" : " students") + " in this class", 90, 250, 400, 40, 1.8f,
                AMBER, Align.left);
        text("Dropping keeps progress and certificates.", 520, 240, 500, 50,
                1.05f, MUTED, Align.topLeft, PixelFonts.Face.SANS).setWrap(true);
        solidButton(ended ? "ENDED  -  past subjects (tap to reopen)"
                : "Running  -  tap when finished", 1030, 245, 520, 46, ended ? new Color(0.5f, 0.33f, 0.1f, 1f) : GOOD,
                () -> {
                    ended = !ended;
                    toast(ended ? "Marked as ended. Press Save to keep it." : "Marked as running. Press Save to keep it.", true);
                    refresh();
                });
        // how lessons open: saved at once (it is not part of the details Save)
        solidButton(cls.manual() ? "Lessons: manual unlock" : "Lessons: self-paced", 1560, 245, 270, 46,
                cls.manual() ? new Color(0.5f, 0.33f, 0.1f, 1f) : BUTTON, this::togglePacing);
        if (students.isEmpty()) {
            text("Nobody is enrolled yet. Search a student above by name, username or student number.", 90, 305, 1700, 40, 1.6f, MUTED, Align.left);
        } else {
            drawRoster(students, scrolled);
        }
        // which grading periods (and the subject) are confirmed complete: certificates wait for this
        text("Certificates are given only for periods marked Done.", 90, 892, 1100, 30, 1.25f, MUTED, Align.left,
                PixelFonts.Face.SANS);
        float bx = 90;
        for (codequest.data.Period p : codequest.data.Period.values()) {
            boolean done = closure.isClosed(p);
            solidButton(p.label() + (done ? ": Done" : ": Open"), bx, 930, 230, 56,
                    done ? GOOD : BUTTON, () -> toggleClosure(p));
            bx += 242;
        }
        solidButton(closure.subject() ? "Subject: Done" : "Subject: Open", bx, 930, 250, 56,
                closure.subject() ? GOOD : BUTTON, () -> toggleClosure(null));
        solidButton(deleteArmed ? "Click again to delete" : "Delete class", 1390, 930, 440, 56,
                deleteArmed ? new Color(0.7f, 0.15f, 0.15f, 1f) : new Color(0.35f, 0.18f, 0.18f, 1f), this::deleteClass);
        if (deleteArmed) {
            text("Deletes the class, its lessons, questions and results.", 1390, 824, 440,
                    56, 1.2f, new Color(1f, 0.6f, 0.55f, 1f), Align.left, PixelFonts.Face.SANS).setWrap(true);
        }
    }

    /** Every student of the class, one row each, in a list that scrolls with the mouse wheel or its bar. */
    private void drawRoster(List<ProfessorData.Student> students, float scrolled) {
        float height = Math.max(LIST_H, students.size() * ROW_STEP + 4);
        Group rows = new Group();
        rows.setSize(LIST_W - 14, height);
        // the helpers measure y from the top of the screen, so the list's own top edge sits this far down from it
        float top = VIRTUAL_HEIGHT - height;
        fill(rows, () -> {
            for (int i = 0; i < students.size(); i++) {
                ProfessorData.Student s = students.get(i);
                float y = top + 3 + i * ROW_STEP;
                rect(90 - LIST_X, y, 1720, 49, ROW);
                text(s.username(), 110 - LIST_X, y, 500, 49, 1.6f, Color.WHITE, Align.left).setEllipsis(true);
                text(s.label(), 640 - LIST_X, y, 610, 49, 1.4f, MUTED, Align.left, PixelFonts.Face.SANS).setEllipsis(true);
                solidButton("Analysis", 1270 - LIST_X, y + 4, 170, 41, new Color(0.2f, 0.42f, 0.78f, 1f),
                        () -> game.setScreen(new ProfessorStudentAnalysisScreen(game, username, cls, s,
                                () -> game.setScreen(new ProfessorClassManagementScreen(game, username, cls)))));
                boolean armed = dropArmed == s.id();
                solidButton(armed ? "Click again to drop" : "Drop", 1460 - LIST_X, y + 4, 330, 41,
                        armed ? new Color(0.6f, 0.2f, 0.2f, 1f) : new Color(0.35f, 0.18f, 0.18f, 1f),
                        () -> drop(s, students));
            }
        });
        if (rosterStyle == null) {
            rosterStyle = scrollStyle();
        }
        roster = new ScrollPane(rows, rosterStyle);
        roster.setFadeScrollBars(false);
        roster.setScrollingDisabled(true, false);
        roster.setFlickScroll(false);
        roster.setOverscroll(false, false);
        placeTopLeft(roster, LIST_X, LIST_Y, LIST_W, LIST_H);
        addToScreen(roster);
        roster.validate();
        roster.setScrollY(scrolled);
        roster.updateVisualScroll();
        stage.setScrollFocus(roster); // the wheel scrolls the list without clicking it first
    }

    private void add() {
        String name = addField.getText().trim();
        if (name.isEmpty()) {
            toast("Type the student's username.", false);
            return;
        }
        load("Adding the student...", () -> data.enrollStudent(cls.id(), name), result -> {
            switch (result) {
                case ENROLLED -> {
                    addField.setText("");
                    refresh();
                    toast(name + " added to " + cls.sectionName() + ".", true);
                }
                case NO_SUCH_STUDENT -> toast("No account named '" + name + "'.", false);
                case NOT_A_STUDENT -> toast("'" + name + "' is not a student account.", false);
                case ALREADY_ENROLLED -> toast(name + " is already in this class.", false);
                default -> toast("Could not add the student. Check your connection.", false);
            }
        });
    }

    private void drop(ProfessorData.Student student, List<ProfessorData.Student> current) {
        if (dropArmed != student.id()) {
            dropArmed = student.id();
            deleteArmed = false;
            rebuild(current);
            return;
        }
        dropArmed = -1;
        load("Dropping the student...", () -> data.dropStudent(cls.id(), student.id()), ok -> {
            refresh();
            toast(ok ? student.username() + " dropped from the class." : "Could not drop the student.", ok);
        });
    }

    private void saveDetails() {
        String section = nameField.getText().trim();
        String course = courseField.getText().trim();
        if (section.isEmpty()) {
            toast("The class needs a section name.", false);
            return;
        }
        String finalCourse = course.isEmpty() ? cls.courseCode() : course;
        String subject = subjectField.getText().trim();
        String term = termField.getText().trim();
        boolean nowEnded = ended;
        load("Saving...", () -> data.updateClass(cls.id(), section, finalCourse, subject, term, nowEnded), ok -> {
            if (ok) {
                setCls(new ClassInfo(cls.id(), finalCourse, section, cls.language(), cls.studentCount(), cls.lessonCount(),
                        subject.isEmpty() ? null : subject, term.isEmpty() ? null : term, nowEnded, cls.joinCode(), cls.pacing()));
                toast("Class details saved.", true);
            } else {
                toast("Could not save. Check your connection.", false);
            }
        });
    }

    private void setCls(ClassInfo updated) {
        cls = updated;
        current[0] = updated;
    }

    /** Switches between self-paced lessons and lessons the professor unlocks one by one. */
    /** Marks a grading period (null: the whole subject) as complete or open again; certificates wait for it. */
    private void toggleClosure(codequest.data.Period period) {
        ProfessorData.Closure now = closure;
        java.util.Set<codequest.data.Period> periods = new java.util.LinkedHashSet<>(now.periods());
        boolean subject = now.subject();
        if (period == null) {
            subject = !subject;
        } else if (!periods.remove(period)) {
            periods.add(period);
        }
        ProfessorData.Closure next = new ProfessorData.Closure(periods, subject);
        load("Saving...", () -> data.saveClosure(cls.id(), next), ok -> {
            if (!ok) {
                toast("Could not save. Check your connection.", false);
                return;
            }
            toast(period == null ? (next.subject() ? "Subject marked Done." : "Subject open again.")
                    : period.label() + (next.isClosed(period) ? " marked Done." : " open again."), true);
            refresh();
        });
    }

    private void togglePacing() {
        String next = cls.manual() ? ClassInfo.SELF_PACED : ClassInfo.MANUAL;
        load("Saving...", () -> data.updatePacing(cls.id(), next), ok -> {
            if (!ok) {
                toast("Could not change how lessons open. Check your connection.", false);
                return;
            }
            setCls(cls.withPacing(next));
            toast(ClassInfo.MANUAL.equals(next)
                    ? "Manual: lessons stay locked until you unlock them."
                    : "Self-paced: lessons open as students finish the one before.", true);
            refresh();
        });
    }

    private void deleteClass() {
        if (!deleteArmed) {
            deleteArmed = true;
            dropArmed = -1;
            refresh();
            return;
        }
        load("Deleting the class...", () -> data.deleteClass(cls.id()), ok -> {
            if (ok) {
                game.setScreen(new ProfessorDashboardScreen(game, username));
            } else {
                toast("Could not delete the class.", false);
            }
        });
    }
}
