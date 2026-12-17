package dev.nquangit.corestra.ui.component;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JOptionPane;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;
import java.awt.AWTEvent;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsEnvironment;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.AWTEventListener;
import java.awt.event.ComponentEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * OK/Cancel form dialogs that fit small screens: resizable, bounded to the owner's monitor,
 * scrolled when the form is taller than the screen, polished like the main tabs, and with any
 * in-progress table cell edit committed before the caller reads the form.
 */
public final class FormDialogs {
    private FormDialogs() {
    }

    /** Size preference prefix: {@code corestra.dialog.size.<key>} = {@code "WxH"}. */
    public static final String SIZE_PREFIX = "corestra.dialog.size.";
    // A size within this many pixels of the one the code set is not a user resize (window managers nudge sizes).
    private static final int RESIZE_TOLERANCE = 3;
    private static final int MIN_REMEMBERED_WIDTH = 240, MIN_REMEMBERED_HEIGHT = 140;
    private static volatile Function<String, String> sizeReader;
    private static volatile BiConsumer<String, String> sizeWriter;

    /**
     * Installs the process-wide store for remembered dialog sizes (bootstrap: Burp user preferences).
     * {@code null} removes it; without a store sizes are simply not remembered.
     */
    public static void installSizeStore(Function<String, String> reader, BiConsumer<String, String> writer) {
        sizeReader = reader;
        sizeWriter = writer;
    }

    /**
     * Shows {@code content} in a modal OK/Cancel dialog.
     *
     * @return {@code true} when the user pressed OK
     */
    public static boolean showForm(Component parent, JComponent content, String title) {
        return showForm(parent, content, title, null);
    }

    /**
     * Shows {@code content} in a modal OK/Cancel dialog that reopens at the size the user last gave dialogs of
     * {@code sizeKey} (a stable code constant such as {@code "access.authProvider"}; {@code null} = not remembered).
     *
     * @return {@code true} when the user pressed OK
     */
    public static boolean showForm(Component parent, JComponent content, String title, String sizeKey) {
        UiPolish.apply(content);
        JComponent body = content;
        Rectangle screen = usableScreen(parent);
        Dimension preferred = content.getPreferredSize();
        if (screen != null && (preferred.height > screen.height - 140 || preferred.width > screen.width - 60)) {
            JScrollPane scroll = new JScrollPane(content);
            scroll.setBorder(BorderFactory.createEmptyBorder());
            scroll.getVerticalScrollBar().setUnitIncrement(16);
            scroll.setPreferredSize(new Dimension(Math.min(preferred.width + 20, screen.width - 60),
                    Math.min(preferred.height + 4, screen.height - 140)));
            body = scroll;
        }
        JOptionPane pane = new JOptionPane(body, JOptionPane.PLAIN_MESSAGE, JOptionPane.OK_CANCEL_OPTION);
        JDialog dialog = pane.createDialog(parent, title);
        dialog.setResizable(true);
        if (screen != null) {
            dialog.setSize(Math.min(dialog.getWidth(), screen.width), Math.min(dialog.getHeight(), screen.height));
            dialog.setLocationRelativeTo(parent);
        }
        autoFit(dialog, sizeKey);
        dialog.setVisible(true);
        dialog.dispose();
        Object value = pane.getValue();
        commitEdits(content);
        return value instanceof Integer option && option == JOptionPane.OK_OPTION;
    }

    /** {@link #autoFit(Window, String)} without remembering the size. */
    public static void autoFit(Window window) {
        autoFit(window, null);
    }

    /**
     * Refits {@code window} whenever a component inside it is shown or hidden (for example rule
     * fields that appear for one extractor type). Until the user resizes the window the height follows
     * the content and the width only grows; once the user resized it (or it opened at a remembered size)
     * it never shrinks and only grows when the content needs more room. The window never exceeds or
     * leaves its screen. The listener is removed when the window closes. Call after the window's
     * initial size is set; {@code sizeKey} as in {@link #rememberSize}.
     */
    public static void autoFit(Window window, String sizeKey) {
        if (window == null || GraphicsEnvironment.isHeadless()) return;
        Fit fit = rememberSize(window, sizeKey);
        boolean[] pending = {false};
        AWTEventListener listener = event -> {
            int id = event.getID();
            if ((id != ComponentEvent.COMPONENT_SHOWN && id != ComponentEvent.COMPONENT_HIDDEN)
                    || !(event.getSource() instanceof Component source) || source == window
                    || !window.isShowing() || !SwingUtilities.isDescendingFrom(source, window)
                    || SwingUtilities.getAncestorOfClass(JPopupMenu.class, source) != null || pending[0]) {
                return;
            }
            pending[0] = true; // one refit per burst of visibility changes
            SwingUtilities.invokeLater(() -> {
                pending[0] = false;
                fitToContent(window, fit);
            });
        };
        Toolkit.getDefaultToolkit().addAWTEventListener(listener, AWTEvent.COMPONENT_EVENT_MASK);
        window.addWindowListener(new WindowAdapter() {
            @Override public void windowClosed(WindowEvent event) {
                Toolkit.getDefaultToolkit().removeAWTEventListener(listener);
            }
        });
    }

    /**
     * Reopens {@code window} at the size the user last gave windows of {@code sizeKey} (clamped to the
     * screen, centred on the owner) and stores its size on close when the user resized it. Call after the
     * window's initial size is set. Does nothing to the size when {@code sizeKey} is null or none is stored.
     */
    public static Fit rememberSize(Window window, String sizeKey) {
        Fit fit = new Fit(window.getSize());
        if (sizeKey == null || GraphicsEnvironment.isHeadless()) return fit;
        Dimension stored = parseSize(read(sizeKey));
        if (stored != null) {
            Rectangle screen = usableScreen(window.getOwner() != null ? window.getOwner() : window);
            window.setSize(clampSize(stored, screen));
            window.setLocationRelativeTo(window.getOwner());
            fit.lastAuto = null; // a remembered size is the user's choice: never shrink it
        }
        window.addWindowListener(new WindowAdapter() {
            @Override public void windowClosed(WindowEvent event) {
                if (userResized(window.getSize(), fit.lastAuto)) write(sizeKey, formatSize(window.getSize()));
            }
        });
        return fit;
    }

    /** Sizing memory of one window: the size the code last set, {@code null} once the user sized it. */
    public static final class Fit {
        private Dimension lastAuto;

        private Fit(Dimension lastAuto) {
            this.lastAuto = lastAuto;
        }
    }

    static void fitToContent(Window window, Fit fit) {
        if (!window.isShowing()) return;
        boolean user = userResized(window.getSize(), fit.lastAuto);
        Rectangle bounds = fittedBounds(window.getBounds(), user ? null : fit.lastAuto, window.getPreferredSize(),
                usableScreen(window));
        fit.lastAuto = user ? null : bounds.getSize();
        if (bounds.equals(window.getBounds())) return;
        window.setBounds(bounds);
        window.validate();
    }

    /** True when {@code current} is not the size the code set last ({@code lastAuto} null = the user already sized it). */
    static boolean userResized(Dimension current, Dimension lastAuto) {
        return lastAuto == null || Math.abs(current.width - lastAuto.width) > RESIZE_TOLERANCE
                || Math.abs(current.height - lastAuto.height) > RESIZE_TOLERANCE;
    }

    /**
     * Next bounds of a refitting window: the width only grows to the content; the height follows the content
     * until the user resized the window (see {@link #userResized}), after which it only grows too. Bounded to
     * and kept on {@code screen} (null = unbounded).
     */
    static Rectangle fittedBounds(Rectangle current, Dimension lastAuto, Dimension preferred, Rectangle screen) {
        int width = Math.max(current.width, preferred.width);
        int height = userResized(current.getSize(), lastAuto) ? Math.max(current.height, preferred.height) : preferred.height;
        Rectangle bounds = new Rectangle(current.x, current.y, width, height);
        if (screen != null) {
            bounds.width = Math.min(width, screen.width);
            bounds.height = Math.min(height, screen.height);
            bounds.x = Math.max(screen.x, Math.min(bounds.x, screen.x + screen.width - bounds.width));
            bounds.y = Math.max(screen.y, Math.min(bounds.y, screen.y + screen.height - bounds.height));
        }
        return bounds;
    }

    /** A remembered size bounded to {@code screen} (null = unbounded) and never smaller than a usable minimum. */
    static Dimension clampSize(Dimension size, Rectangle screen) {
        int width = Math.max(MIN_REMEMBERED_WIDTH, size.width), height = Math.max(MIN_REMEMBERED_HEIGHT, size.height);
        return screen == null ? new Dimension(width, height)
                : new Dimension(Math.min(width, screen.width), Math.min(height, screen.height));
    }

    /** Parses {@code "WxH"}; null when absent or malformed. */
    static Dimension parseSize(String text) {
        if (text == null) return null;
        String[] parts = text.strip().split("x", -1);
        if (parts.length != 2) return null;
        try {
            int width = Integer.parseInt(parts[0]), height = Integer.parseInt(parts[1]);
            return width > 0 && height > 0 ? new Dimension(width, height) : null;
        } catch (NumberFormatException malformed) {
            return null;
        }
    }

    static String formatSize(Dimension size) {
        return size.width + "x" + size.height;
    }

    private static String read(String key) {
        Function<String, String> reader = sizeReader;
        return reader == null ? null : reader.apply(SIZE_PREFIX + key);
    }

    private static void write(String key, String value) {
        BiConsumer<String, String> writer = sizeWriter;
        if (writer != null) writer.accept(SIZE_PREFIX + key, value);
    }

    /** Commits every in-progress table cell edit below {@code root} so models hold the typed values. */
    public static void commitEdits(Component root) {
        if (root instanceof JTable table && table.isEditing() && !table.getCellEditor().stopCellEditing()) {
            table.getCellEditor().cancelCellEditing();
        }
        if (root instanceof Container container) {
            for (Component child : container.getComponents()) {
                commitEdits(child);
            }
        }
    }

    private static Rectangle usableScreen(Component parent) {
        if (GraphicsEnvironment.isHeadless()) return null;
        GraphicsConfiguration configuration = parent == null ? null : parent.getGraphicsConfiguration();
        if (configuration == null) {
            configuration = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().getDefaultConfiguration();
        }
        Rectangle bounds = configuration.getBounds();
        Insets insets = Toolkit.getDefaultToolkit().getScreenInsets(configuration);
        return new Rectangle(bounds.x + insets.left, bounds.y + insets.top,
                bounds.width - insets.left - insets.right, bounds.height - insets.top - insets.bottom);
    }
}
