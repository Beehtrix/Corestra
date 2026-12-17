package dev.nquangit.corestra.ui;

import burp.api.montoya.MontoyaApi;
import dev.nquangit.corestra.ui.access.AccessTestingPanel;
import dev.nquangit.corestra.ui.access.AuthenticationPanel;
import dev.nquangit.corestra.ui.flowise.FlowisePanel;
import dev.nquangit.corestra.ui.project.ProjectPanel;
import dev.nquangit.corestra.ui.session.SessionHandlerPanel;
import dev.nquangit.corestra.ui.component.OverlayHost;
import dev.nquangit.corestra.ui.component.UiPolish;

import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import java.awt.BorderLayout;
import java.util.Objects;

/**
 * The root Swing panel registered as a Burp Suite tab for the Corestra extension.
 *
 * <p>Uses a {@link JTabbedPane} with {@link JTabbedPane#TOP} tab placement as the outer shell.
 * Authentication is a shared workspace used by Flowise, Session Handler, and Access Testing.</p>
 */
public final class CorestraRootPanel extends JPanel {
    private final JTabbedPane tabs;
    private JPanel manualTesting;

    /**
     * Creates the root panel and applies the active Burp theme.
     *
     * @param flowisePanel the Flowise editor panel to embed as the first tab
     * @param projectPanel the Project panel to embed as the final tab
     * @param sessionHandlerPanel the Session Handler panel
     * @param accessTestingPanel the Access Testing panel
     * @param api          the Montoya API instance used for theme application
     * @throws NullPointerException if any argument is {@code null}
     */
    public CorestraRootPanel(
            FlowisePanel flowisePanel,
            ProjectPanel projectPanel,
            SessionHandlerPanel sessionHandlerPanel,
            AccessTestingPanel accessTestingPanel,
            MontoyaApi api) {
        this(flowisePanel, projectPanel, null, sessionHandlerPanel, accessTestingPanel, api);
    }

    /** Creates the root panel with a shared Authentication tab. */
    public CorestraRootPanel(
            FlowisePanel flowisePanel,
            ProjectPanel projectPanel,
            AuthenticationPanel authenticationPanel,
            SessionHandlerPanel sessionHandlerPanel,
            AccessTestingPanel accessTestingPanel,
            MontoyaApi api) {
        super(new BorderLayout());
        Objects.requireNonNull(flowisePanel, "flowisePanel");
        Objects.requireNonNull(projectPanel, "projectPanel");
        Objects.requireNonNull(sessionHandlerPanel, "sessionHandlerPanel");
        Objects.requireNonNull(accessTestingPanel, "accessTestingPanel");
        Objects.requireNonNull(api, "api");

        // Up to ten top-level tabs: scroll instead of stacking rows on small windows.
        tabs = new JTabbedPane(JTabbedPane.TOP, JTabbedPane.SCROLL_TAB_LAYOUT);
        tabs.addTab("Flowise", flowisePanel);
        tabs.setToolTipTextAt(tabs.getTabCount() - 1, "Build and run reusable multi-step HTTP flows.");
        if (authenticationPanel != null) {
            tabs.addTab("Authentication", authenticationPanel);
            tabs.setToolTipTextAt(tabs.getTabCount() - 1, "Manage shared providers, actors, credentials, and auth state.");
        }
        tabs.addTab("Session Handler", sessionHandlerPanel);
        tabs.setToolTipTextAt(tabs.getTabCount() - 1, "Apply scoped authentication and session state to Burp traffic.");
        tabs.addTab("Access Testing", accessTestingPanel);
        tabs.setToolTipTextAt(tabs.getTabCount() - 1, "Build and execute access-control test matrices.");
        tabs.addTab("Project", projectPanel);
        tabs.setToolTipTextAt(tabs.getTabCount() - 1, "Project metadata, transport settings, import/export, and storage.");
        tabs.addChangeListener(event -> {
            if (tabs.getSelectedComponent() == projectPanel) {
                projectPanel.refreshProjectDataUsage();
            }
            if (authenticationPanel != null && tabs.getSelectedComponent() == authenticationPanel) {
                authenticationPanel.refreshUi();
            }
            if (tabs.getSelectedComponent() == accessTestingPanel) {
                accessTestingPanel.refreshUi();
            }
        });
        if (authenticationPanel != null) {
            accessTestingPanel.setAuthenticationNavigator(
                    () -> tabs.setSelectedComponent(authenticationPanel));
        }
        // Drawers (ui.component.Drawer) open over the tab that opened them; themed like tab content.
        OverlayHost overlayHost = new OverlayHost(tabs);
        overlayHost.setTabs(tabs);
        overlayHost.setThemeApplier(component -> {
            ThemeCoordinator.applyTheme(component, api);
            UiPolish.apply(component);
        });
        add(overlayHost, BorderLayout.CENTER);

        ThemeCoordinator.applyTheme(this, api);
        UiPolish.apply(this);
    }
    /** Installs Manual Testing beside Flowise while keeping Project last. */
    public void installManualTesting(JPanel panel, MontoyaApi api) {
        if (manualTesting != null) throw new IllegalStateException("Manual workspace already installed");
        manualTesting = Objects.requireNonNull(panel);
        tabs.insertTab("Manual Testing", null, panel, "Edit independent request templates and test flows manually.", 1);
        ThemeCoordinator.applyTheme(panel, api); UiPolish.apply(panel);
    }

    /**
     * Installs the Watch configuration tab immediately before the last (Project) tab.
     *
     * @param panel Watch panel
     * @param api   Montoya API used for theming
     */
    public void installWatch(JPanel panel, MontoyaApi api) {
        Objects.requireNonNull(panel);
        tabs.insertTab("Watch", null, panel,
                "Before/after state checks around Repeater requests (e.g. balance after a transfer).",
                Math.max(0, tabs.getTabCount() - 1));
        ThemeCoordinator.applyTheme(panel, api); UiPolish.apply(panel);
    }

    /**
     * Installs the Global Retry tab immediately before the last (Project) tab.
     *
     * @param panel Global Retry panel
     * @param api   Montoya API used for theming
     */
    public void installGlobalRetry(JPanel panel, MontoyaApi api) {
        Objects.requireNonNull(panel);
        tabs.insertTab("Global Retry", null, panel,
                "Retry rate-limited / WAF-blocked responses on live Proxy, Repeater, Intruder and Scanner traffic.",
                Math.max(0, tabs.getTabCount() - 1));
        ThemeCoordinator.applyTheme(panel, api); UiPolish.apply(panel);
    }

    /**
     * Installs the Log tab immediately before the last (Project) tab. A red pill beside its title shows the
     * number of errors and warnings reported since the tab was last shown.
     *
     * @param panel Log panel
     * @param api   Montoya API used for theming
     */
    public void installLog(dev.nquangit.corestra.ui.log.LogPanel panel, MontoyaApi api) {
        Objects.requireNonNull(panel);
        tabs.insertTab("Log", null, panel, "Everything Corestra did at runtime (kept in memory only, never saved).",
                Math.max(0, tabs.getTabCount() - 1));
        // Tab component (title + pill): moves with the tab when later tabs are inserted; the title text stays "Log".
        var badge = new dev.nquangit.corestra.ui.log.LogTabBadge("Log");
        tabs.setTabComponentAt(tabs.indexOfComponent(panel), badge);
        panel.setUnseenListener(badge::setCount);
        tabs.addChangeListener(event -> {
            if (tabs.getSelectedComponent() == panel) panel.markSeen();
        });
        ThemeCoordinator.applyTheme(panel, api); UiPolish.apply(panel);
    }

    /** Titles of every top-level tab, in order. */
    public java.util.List<String> tabTitles() {
        java.util.List<String> titles = new java.util.ArrayList<>();
        for (int i = 0; i < tabs.getTabCount(); i++) titles.add(tabs.getTitleAt(i));
        return titles;
    }

    /** Selects the top-level tab titled {@code title}; returns its component, or null when there is none. */
    public java.awt.Component showTab(String title) {
        int index = tabs.indexOfTab(title);
        if (index < 0) return null;
        tabs.setSelectedIndex(index);
        return tabs.getComponentAt(index);
    }

    /** The selected top-level tab's component. */
    public java.awt.Component selectedTab() {
        return tabs.getSelectedComponent();
    }

    /** Binds the command palette key (customizable, works anywhere inside the Corestra tab). */
    public void installCommandPalette(dev.nquangit.corestra.ui.palette.CommandRegistry registry) {
        Objects.requireNonNull(registry, "registry");
        putClientProperty(dev.nquangit.corestra.ui.component.ChooserPopup.TOP_CENTER, Boolean.TRUE);
        getActionMap().put("corestraCommandPalette", new javax.swing.AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent e) {
                dev.nquangit.corestra.ui.palette.CommandPalette.show(CorestraRootPanel.this, registry);
            }

            // Window-wide binding (works right after clicking a Corestra tab title), but only while Corestra is shown.
            @Override public boolean isEnabled() { return isShowing(); }
        });
        dev.nquangit.corestra.ui.component.HotkeyBinder.bind(this, WHEN_IN_FOCUSED_WINDOW,
                dev.nquangit.corestra.actions.HotkeyAction.COMMAND_PALETTE, "corestraCommandPalette");
    }

    /** Navigates to the explicitly installed manual workspace. */
    public void showManualTesting() { if (manualTesting != null) tabs.setSelectedComponent(manualTesting); }

    /** Shows a dismissible one-line banner above the tabs announcing a newer release. Call on the EDT. */
    public void showUpdateNotice(String current, String latest, String url) {
        JPanel banner = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 8, 4));
        banner.add(new javax.swing.JLabel("Corestra " + latest + " is available (installed: " + current
                + "). Download Corestra.jar from " + url));
        if (java.awt.Desktop.isDesktopSupported()
                && java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.BROWSE)) {
            javax.swing.JButton open = dev.nquangit.corestra.ui.component.StyledButton.primary("Open release page");
            open.addActionListener(e -> {
                try { java.awt.Desktop.getDesktop().browse(java.net.URI.create(url)); }
                catch (Exception ignored) { /* URL is still shown in the label */ }
            });
            banner.add(open);
        }
        javax.swing.JButton dismiss = dev.nquangit.corestra.ui.component.StyledButton.neutral("Dismiss");
        dismiss.addActionListener(e -> { remove(banner); revalidate(); repaint(); });
        banner.add(dismiss);
        add(banner, BorderLayout.NORTH);
        UiPolish.apply(banner);
        revalidate();
        repaint();
    }
}
