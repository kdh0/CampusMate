package campusmate.swing;

import campusmate.model.Category;
import campusmate.model.Task;
import campusmate.service.TaskManager;
import campusmate.storage.FileStore;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

/**
 * 2단계 Swing 버전의 메인 창. 오늘 진행률과 각 기능의 탭을 연결한다.
 * 각 탭은 데이터를 바꾼 뒤 frame.dataChanged()만 부르면 저장과 화면 새로 고침이 된다.
 */
public class MainFrame extends JFrame {
    private static final int ALERT_DAYS = 7;

    private final TaskManager manager;
    private final FileStore store;

    private final JProgressBar todayBar = new JProgressBar(0, 100);
    private final JTabbedPane tabs = new JTabbedPane();
    private final TaskPanel taskPanel;
    private final CalendarPanel calendarPanel;
    private final StatsPanel statsPanel;
    private final CoursePanel coursePanel;

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            FileStore store = new FileStore(FileStore.DEFAULT_PATH);
            try {
                MainFrame frame = new MainFrame(new TaskManager(store.load(), store.loadCourses()), store);
                frame.setVisible(true);
                frame.startupCheck();
            } catch (IOException e) {
                // 파일을 덮어쓰지 않도록 창을 열지 않고 끝낸다.
                JOptionPane.showMessageDialog(null, "데이터를 불러오지 못했습니다.\n" + e.getMessage());
            }
        });
    }

    public MainFrame(TaskManager manager, FileStore store) {
        super("CampusMate - 대학생 과제·할 일 플래너");
        this.manager = manager;
        this.store = store;

        taskPanel = new TaskPanel(this);
        calendarPanel = new CalendarPanel(this);
        statsPanel = new StatsPanel(this);
        coursePanel = new CoursePanel(this);
        tabs.addTab("할 일 목록", taskPanel);
        tabs.addTab("달력", calendarPanel);
        tabs.addTab("통계", statsPanel);
        tabs.addTab("과목 관리", coursePanel);

        todayBar.setStringPainted(true);
        JPanel header = new JPanel(new BorderLayout(10, 0));
        header.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
        JButton todayButton = new JButton("오늘 일정");
        todayButton.addActionListener(e -> {
            calendarPanel.goToDate(LocalDate.now());
            tabs.setSelectedComponent(calendarPanel);
        });
        header.add(todayButton, BorderLayout.WEST);
        header.add(todayBar, BorderLayout.CENTER);
        JButton deadlineButton = new JButton("마감 알림");
        deadlineButton.addActionListener(e -> showDeadlineAlerts(LocalDate.now(), true));
        header.add(deadlineButton, BorderLayout.EAST);

        add(header, BorderLayout.NORTH);
        add(tabs, BorderLayout.CENTER);

        // 창을 닫을 때 자동 저장 (WindowListener)
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                if (save()) dispose();
            }
        });

        setMinimumSize(new Dimension(820, 500));
        setSize(1000, 650);
        setLocationRelativeTo(null); // 화면 가운데
        refreshAll();
    }

    public TaskManager getManager() { return manager; }

    /** 데이터를 바꾼 뒤 호출: 파일에 저장하고 모든 탭을 새로 그린다. */
    public void dataChanged() {
        save();
        refreshAll();
    }

    private void refreshAll() {
        taskPanel.refreshCourses();
        taskPanel.refresh();
        calendarPanel.refresh();
        statsPanel.refresh();
        coursePanel.refresh();

        List<Task> today = manager.getByDate(LocalDate.now());
        int done = TaskManager.countDone(today);
        todayBar.setValue(TaskManager.percent(done, today.size()));
        todayBar.setString("오늘 할 일 " + done + "/" + today.size() + " 완료 (" + todayBar.getValue() + "%)");
    }

    private boolean save() {
        try {
            store.save(manager.getAll(), manager.getCourses());
            return true;
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this, "저장에 실패했습니다.\n" + e.getMessage(),
                    "저장 실패", JOptionPane.ERROR_MESSAGE);
            return false;
        }
    }

    /** 시작할 때 과목 등록, 지난 할 일, 남은 마감 일정을 안내한다. */
    private void startupCheck() {
        if (manager.getCourses().isEmpty()) {
            int answer = JOptionPane.showConfirmDialog(this, "이번 학기 과목을 먼저 등록할까요?",
                    "과목 등록", JOptionPane.YES_NO_OPTION);
            if (answer == JOptionPane.YES_OPTION) {
                tabs.setSelectedComponent(coursePanel);
                coursePanel.addCourse();
            }
        }
        LocalDate today = LocalDate.now();

        List<Task> overdue = manager.getOverdue(today);
        if (!overdue.isEmpty()) {
            StringBuilder msg = new StringBuilder("지난 날 못 한 일이 " + overdue.size() + "개 있습니다.\n\n");
            for (Task task : overdue) msg.append("· ").append(task.getDate()).append("  ").append(task.getTitle()).append("\n");
            msg.append("\n모두 오늘로 옮길까요?");
            int answer = JOptionPane.showConfirmDialog(this, scrollableMessage(msg.toString()),
                    "지난 할 일", JOptionPane.YES_NO_OPTION);
            if (answer == JOptionPane.YES_OPTION) {
                for (Task task : overdue) manager.moveToToday(task.getId(), today);
                dataChanged();
            }
        }

        showDeadlineAlerts(today, false);
    }

    private void showDeadlineAlerts(LocalDate today, boolean showEmpty) {
        List<Task> deadlines = manager.getUpcomingDeadlines(today);
        if (deadlines.isEmpty() && !showEmpty) return;

        StringBuilder urgent = new StringBuilder();
        Map<String, List<Task>> byCourse = new TreeMap<>();
        for (Task task : deadlines) {
            byCourse.computeIfAbsent(task.getCourse(), name -> new ArrayList<>()).add(task);
            if (task.daysLeft(today) <= ALERT_DAYS) {
                appendDeadline(urgent, task, today, true);
            }
        }

        StringBuilder all = new StringBuilder();
        for (Map.Entry<String, List<Task>> entry : byCourse.entrySet()) {
            if (all.length() > 0) all.append("\n");
            all.append(entry.getKey().isEmpty() ? "과목 미지정" : entry.getKey()).append("\n");
            for (Task task : entry.getValue()) appendDeadline(all, task, today, false);
        }
        boolean hasUrgent = urgent.length() > 0;
        JTabbedPane views = new JTabbedPane();
        views.addTab("7일 이내", scrollableMessage(hasUrgent ? urgent.toString()
                : "7일 이내에 마감하는 미완료 과제·시험이 없습니다."));
        views.addTab("전체 (과목별)", scrollableMessage(deadlines.isEmpty()
                ? "남은 미완료 과제·시험이 없습니다." : all.toString()));
        if (!hasUrgent && !deadlines.isEmpty()) views.setSelectedIndex(1);
        JOptionPane.showMessageDialog(this, views, "마감 일정",
                hasUrgent ? JOptionPane.WARNING_MESSAGE : JOptionPane.INFORMATION_MESSAGE);
    }

    private void appendDeadline(StringBuilder text, Task task, LocalDate today, boolean showCourse) {
        text.append("· ").append(task.getDeadline()).append(" [").append(task.getDday(today)).append("] ")
                .append(task.getCategory()).append(" · ");
        if (showCourse && !task.getCourse().isEmpty()) text.append(task.getCourse()).append(" · ");
        text.append(task.getTitle()).append("\n");
    }

    private JScrollPane scrollableMessage(String message) {
        JTextArea text = new JTextArea(message, 8, 44);
        text.setEditable(false);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setCaretPosition(0);
        return new JScrollPane(text);
    }

    /**
     * 추가/수정 입력 창 (할 일 목록 탭, 달력 탭에서 함께 사용).
     * @param task 수정할 항목. null이면 새로 추가한다.
     * @param date 추가할 때 기본 날짜
     */
    public void openTaskForm(Task task, LocalDate date) {
        JTextField titleField = new JTextField(task == null ? "" : task.getTitle(), 20);
        // 과목: 목록(Set)에서 고르거나 새 이름을 직접 입력할 수 있다.
        JComboBox<String> courseBox = new JComboBox<>(manager.getCourses().toArray(new String[0]));
        courseBox.setEditable(true);
        courseBox.setSelectedItem(task == null ? "" : task.getCourse());
        JComboBox<Category> categoryBox = new JComboBox<>(Category.values());
        if (task != null) categoryBox.setSelectedItem(task.getCategory());
        JTextField dateField = new JTextField((task == null ? date : task.getDate()).toString());
        JTextField deadlineField = new JTextField(task == null || task.getDueDate() == null
                ? "" : task.getDueDate().toString());
        JLabel dateLabel = new JLabel();
        JLabel deadlineLabel = new JLabel("마감일 (비워 두면 할 날)");
        Runnable updateDateFields = () -> {
            Category category = (Category) categoryBox.getSelectedItem();
            dateLabel.setText(category == Category.EXAM ? "시험 날" : "할 날");
            boolean assignment = category == Category.ASSIGNMENT;
            deadlineLabel.setEnabled(assignment);
            deadlineField.setEnabled(assignment);
        };
        categoryBox.addActionListener(e -> updateDateFields.run());
        updateDateFields.run();

        JPanel form = new JPanel(new GridLayout(0, 2, 6, 6));
        form.add(new JLabel("내용"));
        form.add(titleField);
        form.add(new JLabel("과목"));
        form.add(courseBox);
        form.add(new JLabel("종류"));
        form.add(categoryBox);
        form.add(dateLabel);
        form.add(dateField);
        form.add(deadlineLabel);
        form.add(deadlineField);
        form.add(new JLabel("날짜 입력"));
        form.add(new JLabel("YYYY-MM-DD 또는 월/일"));

        // 잘못 입력하면 안내 후 같은 창을 다시 띄운다. (입력한 내용은 그대로 남아 있음)
        while (true) {
            int answer = JOptionPane.showConfirmDialog(this, form, task == null ? "추가" : "수정",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (answer != JOptionPane.OK_OPTION) return;
            try {
                LocalDate today = LocalDate.now();
                LocalDate newDate = readDate(dateField.getText(), today, dateLabel.getText());
                String course = (String) courseBox.getEditor().getItem();
                Category category = (Category) categoryBox.getSelectedItem();
                LocalDate dueDate = null;
                if (category == Category.ASSIGNMENT && !deadlineField.getText().isBlank()) {
                    dueDate = readDate(deadlineField.getText(), today, "마감일");
                }
                if (task == null) manager.add(titleField.getText(), course, category, newDate, dueDate);
                else manager.update(task.getId(), titleField.getText(), course, category, newDate, dueDate);
                dataChanged();
                return;
            } catch (IllegalArgumentException e) {
                JOptionPane.showMessageDialog(this, e.getMessage(), "입력 확인", JOptionPane.WARNING_MESSAGE);
            }
        }
    }

    private LocalDate readDate(String input, LocalDate today, String label) {
        LocalDate date = TaskManager.parseDate(input, today);
        if (date == null) {
            throw new IllegalArgumentException(label + "을(를) YYYY-MM-DD 또는 월/일 형식으로 입력해 주세요.");
        }
        return date;
    }
}
