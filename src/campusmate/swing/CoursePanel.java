package campusmate.swing;

import campusmate.service.TaskManager;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ListSelectionModel;

/** 할 일과 별도로 과목을 등록하고 관리한다. */
public class CoursePanel extends JPanel {
    private final MainFrame frame;
    private final TaskManager manager;
    private final DefaultListModel<String> courses = new DefaultListModel<>();
    private final JList<String> list = new JList<>(courses);

    public CoursePanel(MainFrame frame) {
        this.frame = frame;
        manager = frame.getManager();
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        add(new JScrollPane(list), BorderLayout.CENTER);

        JButton add = new JButton("과목 추가");
        JButton rename = new JButton("이름 수정");
        JButton delete = new JButton("과목 삭제");
        add.addActionListener(e -> addCourse());
        rename.addActionListener(e -> editCourse(list.getSelectedValue()));
        delete.addActionListener(e -> deleteSelected());
        rename.setEnabled(false);
        delete.setEnabled(false);
        list.addListSelectionListener(e -> {
            boolean selected = list.getSelectedIndex() >= 0;
            rename.setEnabled(selected);
            delete.setEnabled(selected);
        });

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT));
        buttons.add(add);
        buttons.add(rename);
        buttons.add(delete);
        add(buttons, BorderLayout.SOUTH);
    }

    public void refresh() {
        String selected = list.getSelectedValue();
        courses.clear();
        for (String course : manager.getCourses()) courses.addElement(course);
        if (selected != null) list.setSelectedValue(selected, true);
    }

    public void addCourse() {
        editCourse(null);
    }

    private void editCourse(String original) {
        String text = original == null ? "" : original;
        String title = original == null ? "과목 추가" : "과목 이름 수정";
        while (true) {
            text = (String) JOptionPane.showInputDialog(frame, "과목 이름", title,
                    JOptionPane.PLAIN_MESSAGE, null, null, text);
            if (text == null || text.trim().equals(original)) return;
            try {
                if (original == null) manager.addCourse(text);
                else manager.renameCourse(original, text);
                frame.dataChanged();
                return;
            } catch (IllegalArgumentException e) {
                JOptionPane.showMessageDialog(frame, e.getMessage(), "입력 확인", JOptionPane.WARNING_MESSAGE);
            }
        }
    }

    private void deleteSelected() {
        String course = list.getSelectedValue();
        if (course == null) return;
        int count = manager.getByCourse(course).size();
        String message = "'" + course + "' 과목을 삭제할까요?";
        if (count > 0) message += "\n이 과목에 연결된 항목 " + count + "개도 함께 삭제됩니다.";
        int answer = JOptionPane.showConfirmDialog(frame, message, "과목 삭제",
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (answer == JOptionPane.YES_OPTION) {
            manager.deleteCourse(course);
            frame.dataChanged();
        }
    }
}
