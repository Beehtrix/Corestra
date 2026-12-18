package dev.nquangit.corestra.ui.component;

import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Frame;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * One non-modal window that shows a component moved out of the main UI (the caller reparents, this
 * class only hosts it). At most one window per instance: {@link #open} while open brings it to front. Closing
 * (X, Esc, {@link #close}) hides the window and runs the caller's dock callback, which moves the component back.
 * The window is created once and reused (Burp themes it once), disposed by {@link #disposeAll} on unload.
 * State is EDT-only, so two quick clicks cannot create two windows.
 */
public final class PopOutWindow {

    /** The real window, behind an interface so open / focus / close is testable headless. */
    interface Shell {
        void setContent(JComponent content); // null empties the window
        void setTitle(String title);
        void showAt(Rectangle bounds);
        void toFront();
        void hide();
        void dispose();
        Rectangle bounds();
    }

    private static final Set<PopOutWindow> LIVE = new LinkedHashSet<>();
    static final int DEFAULT_WIDTH = 600, DEFAULT_HEIGHT = 760;

    private final Function<Runnable, Shell> shellFactory;
    private final String prefKey;
    private final Function<String, String> prefRead;
    private final BiConsumer<String, String> prefWrite;
    private final Supplier<Rectangle> burpBounds; // Burp's frame, null when unknown
    private final Supplier<List<Rectangle>> screens;
    private Shell shell;
    private JComponent content;
    private Runnable onDock;
    private String title = "Corestra";

    PopOutWindow(Function<Runnable, Shell> shellFactory, String prefKey, Function<String, String> prefRead,
            BiConsumer<String, String> prefWrite, Supplier<Rectangle> burpBounds, Supplier<List<Rectangle>> screens) {
        this.shellFactory = Objects.requireNonNull(shellFactory);
        this.prefKey = prefKey;
        this.prefRead = prefRead;
        this.prefWrite = prefWrite;
        this.burpBounds = burpBounds;
        this.screens = screens;
        LIVE.add(this);
    }

    /**
     * A JFrame-backed window next to {@code burpFrame} (icon copied from it), themed by {@code themer}, bounds kept
     * in preference {@code prefKey}.
     */
    public static PopOutWindow frame(Frame burpFrame, Consumer<Component> themer, String prefKey,
            Function<String, String> prefRead, BiConsumer<String, String> prefWrite) {
        return new PopOutWindow(close -> new FrameShell(burpFrame, themer, close), prefKey, prefRead, prefWrite,
                () -> burpFrame == null ? null : burpFrame.getBounds(), PopOutWindow::screenBounds);
    }

    /** True while the window shows the content. */
    public boolean isOpen() {
        return content != null;
    }

    /**
     * Shows {@code content} in the window and returns true; when already open, brings it to front and returns false
     * ({@code content} / {@code onDock} are ignored then).
     */
    public boolean open(JComponent content, Runnable onDock) {
        if (this.content != null) {
            shell.toFront();
            return false;
        }
        if (shell == null) shell = shellFactory.apply(this::close);
        this.content = Objects.requireNonNull(content);
        this.onDock = Objects.requireNonNull(onDock);
        shell.setContent(content);
        shell.setTitle(title);
        shell.showAt(place(saved().orElse(null), burpBounds.get(), screens.get()));
        shell.toFront();
        return true;
    }

    /** Brings the open window to front (de-iconified); no-op when closed. */
    public void focus() {
        if (content != null) shell.toFront();
    }

    /** Title shown while open (kept for the next open too). */
    public void setTitle(String title) {
        this.title = title == null ? "Corestra" : title;
        if (content != null) shell.setTitle(this.title);
    }

    String title() {
        return title;
    }

    /** Hides the window, remembers its bounds and runs the dock callback; no-op when closed. */
    public void close() {
        if (content == null) return;
        Rectangle bounds = shell.bounds();
        if (prefWrite != null && prefKey != null && bounds != null) {
            prefWrite.accept(prefKey, bounds.x + "," + bounds.y + "," + bounds.width + "," + bounds.height);
        }
        Runnable dock = onDock;
        content = null;
        onDock = null;
        shell.hide();
        shell.setContent(null);
        dock.run();
    }

    /** Closes (docks) and disposes the window for good. */
    public void dispose() {
        close();
        if (shell != null) shell.dispose();
        shell = null;
        LIVE.remove(this);
    }

    /** Extension unload: docks and disposes every pop-out window (on the EDT). */
    public static void disposeAll() {
        Runnable task = () -> List.copyOf(LIVE).forEach(PopOutWindow::dispose);
        if (SwingUtilities.isEventDispatchThread()) task.run(); else SwingUtilities.invokeLater(task);
    }

    private java.util.Optional<Rectangle> saved() {
        String value = prefRead == null || prefKey == null ? null : prefRead.apply(prefKey);
        return java.util.Optional.ofNullable(parseBounds(value));
    }

    static Rectangle parseBounds(String value) {
        if (value == null) return null;
        String[] parts = value.split(",");
        if (parts.length != 4) return null;
        try {
            Rectangle r = new Rectangle(Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim()),
                    Integer.parseInt(parts[2].trim()), Integer.parseInt(parts[3].trim()));
            return r.width > 0 && r.height > 0 ? r : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Just right of the Burp frame's right edge (a monitor there wins), else inside its screen's right side. */
    static Rectangle defaultNextTo(Rectangle burp) {
        if (burp == null) return new Rectangle(100, 100, DEFAULT_WIDTH, DEFAULT_HEIGHT);
        return new Rectangle(burp.x + burp.width - 8, burp.y, DEFAULT_WIDTH, DEFAULT_HEIGHT);
    }

    /**
     * Where the window opens: the saved bounds clamped to the screens; saved on a screen that is gone = the saved size
     * centred on Burp's screen; nothing saved = next to Burp ({@link #defaultNextTo}).
     */
    static Rectangle place(Rectangle saved, Rectangle burp, List<Rectangle> screens) {
        if (saved == null) return clamp(defaultNextTo(burp), screens);
        if (screens == null || screens.isEmpty() || screens.stream().anyMatch(saved::intersects)) return clamp(saved, screens);
        Rectangle home = burp == null ? screens.getFirst() : screenOf(burp, screens);
        return clamp(new Rectangle(home.x + (home.width - saved.width) / 2, home.y + (home.height - saved.height) / 2,
                saved.width, saved.height), screens);
    }

    /**
     * Moves / shrinks {@code wanted} into the screen it overlaps most (or the nearest one when it overlaps none, e.g.
     * after unplugging a monitor), so the window never opens off-screen. No screens = unchanged.
     */
    static Rectangle clamp(Rectangle wanted, List<Rectangle> screens) {
        if (screens == null || screens.isEmpty()) return new Rectangle(wanted);
        Rectangle best = screenOf(wanted, screens);
        int w = Math.min(wanted.width, best.width), h = Math.min(wanted.height, best.height);
        int x = Math.max(best.x, Math.min(wanted.x, best.x + best.width - w));
        int y = Math.max(best.y, Math.min(wanted.y, best.y + best.height - h));
        return new Rectangle(x, y, w, h);
    }

    /** The screen {@code wanted} overlaps most, else the one whose centre is nearest (non-empty {@code screens}). */
    private static Rectangle screenOf(Rectangle wanted, List<Rectangle> screens) {
        Rectangle best = null;
        long bestArea = 0;
        for (Rectangle screen : screens) {
            Rectangle overlap = screen.intersection(wanted);
            long area = overlap.isEmpty() ? 0 : (long) overlap.width * overlap.height;
            if (area > bestArea) { best = screen; bestArea = area; }
        }
        if (best == null) { // nearest screen centre
            double cx = wanted.getCenterX(), cy = wanted.getCenterY(), bestDistance = Double.MAX_VALUE;
            for (Rectangle screen : screens) {
                double d = Math.hypot(screen.getCenterX() - cx, screen.getCenterY() - cy);
                if (d < bestDistance) { best = screen; bestDistance = d; }
            }
        }
        return best;
    }

    /** Usable bounds (minus taskbars) of every connected screen. */
    static List<Rectangle> screenBounds() {
        List<Rectangle> result = new ArrayList<>();
        if (GraphicsEnvironment.isHeadless()) return result;
        for (GraphicsDevice device : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
            GraphicsConfiguration config = device.getDefaultConfiguration();
            Rectangle b = config.getBounds();
            Insets in = Toolkit.getDefaultToolkit().getScreenInsets(config);
            result.add(new Rectangle(b.x + in.left, b.y + in.top, b.width - in.left - in.right, b.height - in.top - in.bottom));
        }
        return result;
    }

    /**
     * Independent JFrame (own taskbar entry, maximizable, can sit behind Burp on another monitor), not an owned
     * JDialog (always floats over Burp and hides with it): the detail is meant to live on a second screen.
     */
    private static final class FrameShell implements Shell {
        private final JFrame frame = new JFrame();

        FrameShell(Frame burpFrame, Consumer<Component> themer, Runnable onClose) {
            frame.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
            if (burpFrame != null) frame.setIconImages(burpFrame.getIconImages());
            frame.getContentPane().setLayout(new BorderLayout());
            frame.addWindowListener(new WindowAdapter() {
                @Override public void windowClosing(WindowEvent event) {
                    onClose.run();
                }
            });
            // Esc reaches the window only when no inner component (table editor, popup, combo) used it.
            frame.getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                    .put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "corestra.popOut.close");
            frame.getRootPane().getActionMap().put("corestra.popOut.close", new AbstractAction() {
                @Override public void actionPerformed(ActionEvent event) {
                    onClose.run();
                }
            });
            if (themer != null) themer.accept(frame.getRootPane()); // Burp re-themes this tree on theme changes
        }

        @Override public void setContent(JComponent content) {
            frame.getContentPane().removeAll();
            if (content != null) frame.getContentPane().add(content, BorderLayout.CENTER);
            frame.getContentPane().revalidate();
            frame.getContentPane().repaint();
        }

        @Override public void setTitle(String title) { frame.setTitle(title); }

        @Override public void showAt(Rectangle bounds) {
            frame.setBounds(bounds);
            frame.setVisible(true);
        }

        @Override public void toFront() {
            if ((frame.getExtendedState() & Frame.ICONIFIED) != 0) {
                frame.setExtendedState(frame.getExtendedState() & ~Frame.ICONIFIED);
            }
            frame.toFront();
            frame.requestFocus();
        }

        @Override public void hide() { frame.setVisible(false); }

        @Override public void dispose() { frame.dispose(); }

        @Override public Rectangle bounds() {
            // a maximized window reopens at its normal size
            return (frame.getExtendedState() & Frame.MAXIMIZED_BOTH) != 0 ? null : frame.getBounds();
        }
    }
}
