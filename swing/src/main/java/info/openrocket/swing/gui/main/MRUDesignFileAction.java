package info.openrocket.swing.gui.main;

import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.beans.PropertyChangeListener;
import java.io.File;
import java.util.List;

/**
 * Implements a menu for the Most-Recently-Used Open Rocket design files.
 */
@SuppressWarnings("serial")
public final class MRUDesignFileAction extends JMenu {

    /**
     * The window to which an open design file action will be parented to (typically an instance of BasicFrame).
     */
    private Window parent;

    /**
     * Constructor.
     *
     * @param s         the I18N menu string
     * @param theParent the window to which an open design file action will be parented to (typically an instance of
     *                  BasicFrame).
     */
    public MRUDesignFileAction(String s, Window theParent) {
        super(s);

        parent = theParent;
        MRUDesignFile opts = MRUDesignFile.getInstance();
        PropertyChangeListener listener = event -> {
            if (MRUDesignFile.MRU_FILE_LIST_PROPERTY.equals(event.getPropertyName())) {
                updateMenu();
            }
        };
        opts.addPropertyChangeListener(listener);
        if (theParent != null) {
            theParent.addWindowListener(new WindowAdapter() {
                @Override
                public void windowClosed(WindowEvent event) {
                    opts.removePropertyChangeListener(listener);
                    theParent.removeWindowListener(this);
                }
            });
        }

        updateMenu();
    }

    /**
     * Create menu items.
     */
    private void updateMenu() {
        removeAll();
        List<String> list = MRUDesignFile.getInstance().getMRUFileList();
        for (String name : list) {
            Action action = createAction(name);
            action.putValue(Action.NAME, name);
            JMenuItem menuItem = new JMenuItem(action);
            add(menuItem);
        }
    }

    /**
     * When a user clicks on one of the recently used design files, open it.
     *
     * @param file the design file name (absolute path)
     *
     * @return the action to open a design file
     */
    private Action createAction(String file) {
        Action action = new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                String command = e.getActionCommand();
                if (BasicFrame.open(new File(command), parent) != null) {
                    MRUDesignFile.getInstance().addFile(command);
                }
                else {
                    MRUDesignFile.getInstance().removeFile(command);
                }
            }
        };

        action.putValue(Action.ACTION_COMMAND_KEY, file);
        return action;
    }

}