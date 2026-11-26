package com.truerandom;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.Timer;
import javax.swing.UIManager;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.awt.geom.RoundRectangle2D;
import java.math.BigInteger;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Modern dark-themed Windows desktop GUI for picking cryptographically random numbers
 * within an arbitrary user-defined integer range.
 */
public final class PickerFrame extends JFrame {

    private static final Color BG_WINDOW = new Color(13, 18, 30);
    private static final Color BG_CARD = new Color(22, 30, 48);
    private static final Color BG_INPUT = new Color(15, 21, 35);
    private static final Color BORDER_SUBTLE = new Color(46, 61, 92);
    private static final Color ACCENT_EMERALD = new Color(52, 211, 153);
    private static final Color ACCENT_EMERALD_DARK = new Color(16, 150, 110);
    private static final Color TEXT_PRIMARY = new Color(241, 245, 249);
    private static final Color TEXT_MUTED = new Color(148, 163, 184);
    private static final Color TEXT_WARN = new Color(251, 113, 133);

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final TrueRandomEngine engine;
    private final JTextField minField;
    private final JTextField maxField;
    private final JSpinner countSpinner;
    private final JCheckBox uniqueCheck;
    private final JCheckBox sortCheck;
    private final JComboBox<RandomAlgorithm> algoCombo;
    private final JLabel algoDescLabel;

    private final JLabel resultHeroLabel;
    private final JTextArea resultMultiArea;
    private final JScrollPane resultMultiScroll;
    private final JLabel statusDetailLabel;
    private final JButton copyBtn;
    private final JProgressBar entropyBar;
    private final JLabel entropyLabel;
    private final JTextArea historyArea;

    private String lastResultText = "";
    private final List<String> historyLines = new ArrayList<>();
    private long lastPointerMixNanos = 0L;

    public PickerFrame(TrueRandomEngine engine) {
        super("TrueRandom Picker");
        this.engine = engine;

        configureLookAndFeel();
        setIconImages(AppIcon.createWindowIcons());
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(640, 620));
        setPreferredSize(new Dimension(700, 660));

        JPanel root = new JPanel(new BorderLayout(0, 10));
        root.setBackground(BG_WINDOW);
        root.setBorder(new EmptyBorder(14, 18, 12, 18));
        setContentPane(root);

        // 1. Header
        root.add(buildHeader(), BorderLayout.NORTH);

        // 2. Center stacked cards
        JPanel centerStack = new JPanel();
        centerStack.setOpaque(false);
        centerStack.setLayout(new BoxLayout(centerStack, BoxLayout.Y_AXIS));

        minField = createNumberField("1");
        maxField = createNumberField("40");
        countSpinner = new JSpinner(new SpinnerNumberModel(1, 1, 1000, 1));
        uniqueCheck = createCheckBox("Unique (no duplicates)", true);
        sortCheck = createCheckBox("Sort ascending", false);
        algoCombo = new JComboBox<>(RandomAlgorithm.values());
        algoDescLabel = new JLabel();

        centerStack.add(buildConfigCard());
        centerStack.add(Box.createVerticalStrut(12));

        resultHeroLabel = new JLabel("—", SwingConstants.CENTER);
        resultMultiArea = new JTextArea();
        resultMultiScroll = new JScrollPane(resultMultiArea);
        statusDetailLabel = new JLabel("Choose a range (e.g., 1 to 40) and press Pick.", SwingConstants.CENTER);
        copyBtn = createSecondaryButton("Copy Result");
        entropyBar = new JProgressBar(0, 100);
        entropyLabel = new JLabel("Entropy Pool: Windows-PRNG + DRBG + LXM  |  Live Jitter: 0");

        centerStack.add(buildResultCard());
        centerStack.add(Box.createVerticalStrut(12));

        historyArea = new JTextArea(6, 40);
        centerStack.add(buildHistoryCard());

        root.add(centerStack, BorderLayout.CENTER);

        // 3. Footer entropy strip
        root.add(buildEntropyFooter(), BorderLayout.SOUTH);

        attachListeners(root);
        updateAlgorithmDescription();

        pack();
        setLocationRelativeTo(null);
    }

    private static void configureLookAndFeel() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
            // Fall back to default L&F
        }
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout(12, 0));
        header.setOpaque(false);

        JPanel titleBox = new JPanel();
        titleBox.setOpaque(false);
        titleBox.setLayout(new BoxLayout(titleBox, BoxLayout.Y_AXIS));

        JLabel title = new JLabel("TrueRandom Picker");
        title.setFont(new Font("Segoe UI", Font.BOLD, 24));
        title.setForeground(TEXT_PRIMARY);

        JLabel subtitle = new JLabel("Cryptographic CSPRNG & Unbiased Rejection Sampling for Windows");
        subtitle.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        subtitle.setForeground(TEXT_MUTED);

        titleBox.add(title);
        titleBox.add(Box.createVerticalStrut(2));
        titleBox.add(subtitle);

        JButton infoBtn = createSecondaryButton("Algorithms & Math");
        infoBtn.addActionListener(e -> showAlgorithmDialog());

        header.add(titleBox, BorderLayout.WEST);
        header.add(infoBtn, BorderLayout.EAST);
        return header;
    }

    private JPanel buildConfigCard() {
        RoundedCard card = new RoundedCard(BG_CARD, BORDER_SUBTLE, 16);
        card.setLayout(new GridBagLayout());
        card.setBorder(new EmptyBorder(16, 18, 16, 18));

        GridBagConstraints gc = new GridBagConstraints();
        gc.insets = new Insets(5, 6, 5, 6);
        gc.fill = GridBagConstraints.HORIZONTAL;

        // Row 0: Labels for Min / Max
        JLabel minLbl = createFieldLabel("From (Min)");
        JLabel maxLbl = createFieldLabel("To (Max)");
        gc.gridy = 0;
        gc.gridx = 0;
        gc.weightx = 0.45;
        card.add(minLbl, gc);

        gc.gridx = 1;
        gc.weightx = 0.0;
        card.add(Box.createHorizontalStrut(40), gc);

        gc.gridx = 2;
        gc.weightx = 0.45;
        card.add(maxLbl, gc);

        // Row 1: Min field, Swap button, Max field
        JButton swapBtn = createSecondaryButton("⇄");
        swapBtn.setToolTipText("Swap Min and Max");
        swapBtn.setFont(new Font("Segoe UI Symbol", Font.BOLD, 15));
        swapBtn.setPreferredSize(new Dimension(48, 40));
        swapBtn.addActionListener(e -> {
            String tmp = minField.getText();
            minField.setText(maxField.getText());
            maxField.setText(tmp);
        });

        gc.gridy = 1;
        gc.gridx = 0;
        gc.weightx = 0.45;
        card.add(minField, gc);

        gc.gridx = 1;
        gc.weightx = 0.0;
        gc.fill = GridBagConstraints.NONE;
        card.add(swapBtn, gc);

        gc.gridx = 2;
        gc.weightx = 0.45;
        gc.fill = GridBagConstraints.HORIZONTAL;
        card.add(maxField, gc);

        // Row 2: Quick Presets
        JPanel presetsPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        presetsPanel.setOpaque(false);
        JLabel presetTag = new JLabel("Presets:");
        presetTag.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        presetTag.setForeground(TEXT_MUTED);
        presetsPanel.add(presetTag);
        presetsPanel.add(createPresetButton("1 – 40", "1", "40"));
        presetsPanel.add(createPresetButton("1 – 100", "1", "100"));
        presetsPanel.add(createPresetButton("1 – 6 (Dice)", "1", "6"));
        presetsPanel.add(createPresetButton("0 – 1 (Coin)", "0", "1"));
        presetsPanel.add(createPresetButton("1 – 1000", "1", "1000"));
        presetsPanel.add(createPresetButton("-100 – 100", "-100", "100"));

        gc.gridy = 2;
        gc.gridx = 0;
        gc.gridwidth = 3;
        gc.insets = new Insets(8, 2, 8, 2);
        card.add(presetsPanel, gc);

        // Row 3: Count & Options
        JPanel optionsRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        optionsRow.setOpaque(false);

        JLabel countLbl = new JLabel("How many numbers:");
        countLbl.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        countLbl.setForeground(TEXT_PRIMARY);

        styleSpinner(countSpinner);
        optionsRow.add(countLbl);
        optionsRow.add(countSpinner);
        optionsRow.add(uniqueCheck);
        optionsRow.add(sortCheck);

        gc.gridy = 3;
        gc.insets = new Insets(4, 2, 8, 2);
        card.add(optionsRow, gc);

        // Row 4: Algorithm Selector
        JPanel algoRow = new JPanel(new BorderLayout(10, 0));
        algoRow.setOpaque(false);
        JLabel algoLbl = new JLabel("Algorithm:");
        algoLbl.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        algoLbl.setForeground(TEXT_PRIMARY);

        styleComboBox(algoCombo);
        algoRow.add(algoLbl, BorderLayout.WEST);
        algoRow.add(algoCombo, BorderLayout.CENTER);

        gc.gridy = 4;
        gc.insets = new Insets(4, 6, 4, 6);
        card.add(algoRow, gc);

        // Row 5: Algorithm description
        algoDescLabel.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        algoDescLabel.setForeground(TEXT_MUTED);
        gc.gridy = 5;
        gc.insets = new Insets(2, 6, 0, 6);
        card.add(algoDescLabel, gc);

        return card;
    }

    private JPanel buildResultCard() {
        RoundedCard card = new RoundedCard(BG_CARD, BORDER_SUBTLE, 16);
        card.setLayout(new BorderLayout(0, 12));
        card.setBorder(new EmptyBorder(18, 20, 18, 20));

        // Center display switches between huge single-number label and scrollable multi-number area
        JPanel displayPanel = new JPanel(new BorderLayout());
        displayPanel.setOpaque(false);
        displayPanel.setPreferredSize(new Dimension(600, 96));

        resultHeroLabel.setFont(new Font("Consolas", Font.BOLD, 64));
        resultHeroLabel.setForeground(ACCENT_EMERALD);

        resultMultiArea.setEditable(false);
        resultMultiArea.setLineWrap(true);
        resultMultiArea.setWrapStyleWord(true);
        resultMultiArea.setBackground(BG_INPUT);
        resultMultiArea.setForeground(ACCENT_EMERALD);
        resultMultiArea.setFont(new Font("Consolas", Font.BOLD, 20));
        resultMultiArea.setBorder(new EmptyBorder(10, 12, 10, 12));

        resultMultiScroll.setBorder(BorderFactory.createLineBorder(BORDER_SUBTLE));
        resultMultiScroll.setVisible(false);

        displayPanel.add(resultHeroLabel, BorderLayout.CENTER);

        statusDetailLabel.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        statusDetailLabel.setForeground(TEXT_MUTED);

        // Buttons row
        JButton pickBtn = createPrimaryButton("Pick Random Number");
        pickBtn.addActionListener(e -> performPick());
        getRootPane().setDefaultButton(pickBtn);

        copyBtn.setEnabled(false);
        copyBtn.addActionListener(e -> copyLastResult());

        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 0));
        btnRow.setOpaque(false);
        btnRow.add(pickBtn);
        btnRow.add(copyBtn);

        JPanel bottomBox = new JPanel();
        bottomBox.setOpaque(false);
        bottomBox.setLayout(new BoxLayout(bottomBox, BoxLayout.Y_AXIS));
        statusDetailLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
        btnRow.setAlignmentX(Component.CENTER_ALIGNMENT);
        bottomBox.add(statusDetailLabel);
        bottomBox.add(Box.createVerticalStrut(12));
        bottomBox.add(btnRow);

        card.add(displayPanel, BorderLayout.CENTER);
        card.add(bottomBox, BorderLayout.SOUTH);

        // Keep reference to displayPanel via client property to swap hero/multi cleanly
        resultHeroLabel.putClientProperty("container", displayPanel);
        return card;
    }

    private JPanel buildHistoryCard() {
        RoundedCard card = new RoundedCard(BG_CARD, BORDER_SUBTLE, 16);
        card.setLayout(new BorderLayout(0, 8));
        card.setBorder(new EmptyBorder(12, 16, 12, 16));

        JPanel topRow = new JPanel(new BorderLayout());
        topRow.setOpaque(false);
        JLabel hdr = new JLabel("Recent Picks");
        hdr.setFont(new Font("Segoe UI", Font.BOLD, 13));
        hdr.setForeground(TEXT_PRIMARY);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        actions.setOpaque(false);
        JButton copyAllBtn = createCompactButton("Copy All");
        JButton clearBtn = createCompactButton("Clear");
        copyAllBtn.addActionListener(e -> {
            if (!historyLines.isEmpty()) {
                copyToClipboard(String.join(System.lineSeparator(), historyLines));
            }
        });
        clearBtn.addActionListener(e -> {
            historyLines.clear();
            historyArea.setText("");
        });
        actions.add(copyAllBtn);
        actions.add(clearBtn);

        topRow.add(hdr, BorderLayout.WEST);
        topRow.add(actions, BorderLayout.EAST);

        historyArea.setEditable(false);
        historyArea.setBackground(BG_INPUT);
        historyArea.setForeground(TEXT_MUTED);
        historyArea.setFont(new Font("Consolas", Font.PLAIN, 12));
        historyArea.setBorder(new EmptyBorder(8, 10, 8, 10));

        JScrollPane scroll = new JScrollPane(historyArea);
        scroll.setBorder(BorderFactory.createLineBorder(BORDER_SUBTLE));
        scroll.setPreferredSize(new Dimension(600, 96));

        card.add(topRow, BorderLayout.NORTH);
        card.add(scroll, BorderLayout.CENTER);
        return card;
    }

    private JPanel buildEntropyFooter() {
        JPanel footer = new JPanel(new BorderLayout(12, 0));
        footer.setOpaque(false);
        footer.setBorder(new EmptyBorder(4, 4, 0, 4));

        entropyLabel.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        entropyLabel.setForeground(TEXT_MUTED);

        entropyBar.setPreferredSize(new Dimension(150, 10));
        entropyBar.setValue(35);
        entropyBar.setForeground(ACCENT_EMERALD);
        entropyBar.setBackground(BG_CARD);
        entropyBar.setBorderPainted(false);

        footer.add(entropyLabel, BorderLayout.WEST);
        footer.add(entropyBar, BorderLayout.EAST);
        return footer;
    }

    private void attachListeners(JPanel root) {
        algoCombo.addActionListener(e -> updateAlgorithmDescription());

        // Absorb mouse jitter whenever user moves mouse inside the window
        MouseMotionAdapter motionCollector = new MouseMotionAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                long now = System.nanoTime();
                if (now - lastPointerMixNanos > 8_000_000L) { // throttle ~125 Hz
                    lastPointerMixNanos = now;
                    engine.getEntropyCollector().addPointerSample(e.getXOnScreen(), e.getYOnScreen(), 2);
                    refreshEntropyIndicator();
                }
            }
        };
        MouseAdapter clickCollector = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                engine.getEntropyCollector().addPointerSample(e.getXOnScreen(), e.getYOnScreen(), 3);
                refreshEntropyIndicator();
            }
        };
        attachRecursiveMouseListeners(root, motionCollector, clickCollector);
    }

    private void attachRecursiveMouseListeners(
            Component comp,
            MouseMotionAdapter motion,
            MouseAdapter click
    ) {
        comp.addMouseMotionListener(motion);
        comp.addMouseListener(click);
        if (comp instanceof java.awt.Container container) {
            for (Component child : container.getComponents()) {
                attachRecursiveMouseListeners(child, motion, click);
            }
        }
    }

    private void updateAlgorithmDescription() {
        RandomAlgorithm selected = (RandomAlgorithm) algoCombo.getSelectedItem();
        if (selected != null) {
            algoDescLabel.setText("<html><body style='width:600px'>" + selected.getDescription() + "</body></html>");
        }
    }

    private void refreshEntropyIndicator() {
        EntropyCollector ec = engine.getEntropyCollector();
        long ui = ec.getUiSamples();
        long total = ec.getTotalSamples();
        int pct = (int) Math.min(100, 35 + (ui % 66));
        entropyBar.setValue(pct);
        entropyLabel.setText(
                "OS CSPRNG: Windows-PRNG (Active)  |  Entropy Pool Draws/Samples: " + total + " (" + ui + " pointer)"
        );
    }

    private void performPick() {
        BigInteger min;
        BigInteger max;
        try {
            min = new BigInteger(minField.getText().trim().replace(",", "").replace("_", ""));
        } catch (NumberFormatException ex) {
            showError("Invalid minimum value. Please enter an integer (e.g., 1).");
            minField.requestFocusInWindow();
            return;
        }
        try {
            max = new BigInteger(maxField.getText().trim().replace(",", "").replace("_", ""));
        } catch (NumberFormatException ex) {
            showError("Invalid maximum value. Please enter an integer (e.g., 40).");
            maxField.requestFocusInWindow();
            return;
        }

        int count = ((Number) countSpinner.getValue()).intValue();
        boolean unique = uniqueCheck.isSelected();
        boolean sorted = sortCheck.isSelected();
        RandomAlgorithm algo = (RandomAlgorithm) algoCombo.getSelectedItem();
        if (algo == null) {
            algo = RandomAlgorithm.HYBRID_CSPRNG;
        }

        try {
            TrueRandomEngine.PickBatchResult result = engine.pickMany(min, max, count, unique, algo);
            List<BigInteger> numbers = new ArrayList<>(result.numbers());
            if (sorted && numbers.size() > 1) {
                Collections.sort(numbers);
            }

            displayResult(numbers, result);
            appendHistory(numbers, result);
            refreshEntropyIndicator();
        } catch (IllegalArgumentException ex) {
            showError(ex.getMessage());
        }
    }

    private void displayResult(List<BigInteger> numbers, TrueRandomEngine.PickBatchResult result) {
        JPanel container = (JPanel) resultHeroLabel.getClientProperty("container");
        container.removeAll();

        String formatted = numbers.stream()
                .map(BigInteger::toString)
                .collect(Collectors.joining(", "));
        lastResultText = formatted;
        copyBtn.setEnabled(true);
        copyBtn.setText("Copy Result");

        if (numbers.size() == 1 && formatted.length() <= 14) {
            int fontSize = formatted.length() <= 5 ? 68 : (formatted.length() <= 9 ? 50 : 36);
            resultHeroLabel.setFont(new Font("Consolas", Font.BOLD, fontSize));
            resultHeroLabel.setForeground(ACCENT_EMERALD);
            resultHeroLabel.setText(formatted);
            resultMultiScroll.setVisible(false);
            container.add(resultHeroLabel, BorderLayout.CENTER);
        } else {
            resultMultiArea.setText(formatted);
            resultMultiArea.setCaretPosition(0);
            resultMultiScroll.setVisible(true);
            container.add(resultMultiScroll, BorderLayout.CENTER);
        }

        container.revalidate();
        container.repaint();

        double millis = result.elapsedNanos() / 1_000_000.0;
        statusDetailLabel.setForeground(TEXT_MUTED);
        statusDetailLabel.setText(String.format(
                "Range: %s to %s  |  %s  |  Zero-bias rejection sampling (%d draw%s, %.2f ms)",
                result.min(),
                result.max(),
                shortAlgoName(result.algorithm()),
                result.totalRejectionAttempts(),
                result.totalRejectionAttempts() == 1 ? "" : "s",
                millis
        ));
    }

    private void appendHistory(List<BigInteger> numbers, TrueRandomEngine.PickBatchResult result) {
        String preview = numbers.stream().map(BigInteger::toString).collect(Collectors.joining(", "));
        if (preview.length() > 90) {
            preview = preview.substring(0, 87) + "...";
        }
        String line = String.format(
                "[%s]  %s..%s (%d%s)  ->  %s   [%s]",
                LocalTime.now().format(TIME_FMT),
                result.min(),
                result.max(),
                numbers.size(),
                result.unique() && numbers.size() > 1 ? " unique" : "",
                preview,
                shortAlgoName(result.algorithm())
        );
        historyLines.add(0, line);
        if (historyLines.size() > 50) {
            historyLines.remove(historyLines.size() - 1);
        }
        historyArea.setText(String.join(System.lineSeparator(), historyLines));
        historyArea.setCaretPosition(0);
    }

    private void showError(String message) {
        statusDetailLabel.setForeground(TEXT_WARN);
        statusDetailLabel.setText(message);
    }

    private void copyLastResult() {
        if (!lastResultText.isEmpty()) {
            copyToClipboard(lastResultText);
            copyBtn.setText("Copied!");
            Timer reset = new Timer(1200, e -> copyBtn.setText("Copy Result"));
            reset.setRepeats(false);
            reset.start();
        }
    }

    private static void copyToClipboard(String text) {
        Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(text), null);
    }

    private static String shortAlgoName(RandomAlgorithm algo) {
        return switch (algo) {
            case HYBRID_CSPRNG -> "Hybrid CSPRNG";
            case WINDOWS_PRNG -> "Windows-PRNG";
            case NIST_DRBG -> "NIST DRBG";
            case L128X1024_MIX -> "L128X1024Mix";
            case XOSHIRO_256_PP -> "Xoshiro256++";
        };
    }

    private void showAlgorithmDialog() {
        JDialog dlg = new JDialog(this, "How TrueRandom Picker Works", true);
        dlg.setSize(580, 440);
        dlg.setLocationRelativeTo(this);

        JTextArea area = new JTextArea(
                "Why 'really random' matters & how this app avoids bias:\n\n"
                        + "1. Multi-Layer Cryptographic Entropy (Hybrid CSPRNG)\n"
                        + "   Every pick combines:\n"
                        + "   - Windows OS CSPRNG (Windows-PRNG / CNG kernel & hardware entropy)\n"
                        + "   - NIST SP 800-90A DRBG (256-bit deterministic random bit generator)\n"
                        + "   - L128X1024MixRandom (1152-bit state Java LXM generator)\n"
                        + "   - Live timing jitter + pointer entropy compressed via SHA-512\n\n"
                        + "2. Zero Modulo Bias (Exact Rejection Sampling)\n"
                        + "   Simple generators often do `rand % 40`, which slightly favors lower\n"
                        + "   numbers because 2^32 or 2^64 is not divisible by 40.\n"
                        + "   TrueRandom Picker draws exact bit-length candidates and rejects any\n"
                        + "   value >= (Max - Min + 1), guaranteeing mathematically identical\n"
                        + "   probability for every single number in your range.\n\n"
                        + "3. Unbiased Unique Picks (Sparse Fisher-Yates)\n"
                        + "   When 'Unique' is enabled for multiple numbers, sparse Fisher-Yates\n"
                        + "   shuffling guarantees zero duplicates and exact uniform sampling\n"
                        + "   even for huge ranges."
        );
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setBackground(BG_CARD);
        area.setForeground(TEXT_PRIMARY);
        area.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        area.setBorder(new EmptyBorder(16, 18, 16, 18));

        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(BG_WINDOW);
        panel.add(new JScrollPane(area), BorderLayout.CENTER);

        JButton closeBtn = createPrimaryButton("Close");
        closeBtn.addActionListener(e -> dlg.dispose());
        JPanel btnWrap = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        btnWrap.setBackground(BG_WINDOW);
        btnWrap.add(closeBtn);
        panel.add(btnWrap, BorderLayout.SOUTH);

        dlg.setContentPane(panel);
        dlg.setVisible(true);
    }

    private JTextField createNumberField(String initial) {
        JTextField field = new JTextField(initial);
        field.setFont(new Font("Consolas", Font.BOLD, 18));
        field.setBackground(BG_INPUT);
        field.setForeground(TEXT_PRIMARY);
        field.setCaretColor(ACCENT_EMERALD);
        field.setHorizontalAlignment(SwingConstants.CENTER);
        field.setPreferredSize(new Dimension(200, 40));
        field.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_SUBTLE, 1),
                new EmptyBorder(4, 10, 4, 10)
        ));
        return field;
    }

    private JLabel createFieldLabel(String text) {
        JLabel lbl = new JLabel(text);
        lbl.setFont(new Font("Segoe UI", Font.BOLD, 12));
        lbl.setForeground(TEXT_MUTED);
        return lbl;
    }

    private JButton createPresetButton(String label, String minVal, String maxVal) {
        JButton btn = createCompactButton(label);
        btn.addActionListener(e -> {
            minField.setText(minVal);
            maxField.setText(maxVal);
            performPick();
        });
        return btn;
    }

    private JButton createPrimaryButton(String text) {
        JButton btn = new JButton(text) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                Color top = getModel().isPressed() ? ACCENT_EMERALD_DARK : ACCENT_EMERALD;
                Color bot = getModel().isRollover() ? new Color(16, 185, 129) : ACCENT_EMERALD_DARK;
                g2.setPaint(new GradientPaint(0, 0, top, 0, getHeight(), bot));
                g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 12, 12));
                g2.dispose();
                super.paintComponent(g);
            }
        };
        btn.setFont(new Font("Segoe UI", Font.BOLD, 15));
        btn.setForeground(new Color(9, 17, 25));
        btn.setContentAreaFilled(false);
        btn.setBorderPainted(false);
        btn.setFocusPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.setPreferredSize(new Dimension(220, 42));
        return btn;
    }

    private JButton createSecondaryButton(String text) {
        JButton btn = new JButton(text);
        btn.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btn.setForeground(TEXT_PRIMARY);
        btn.setBackground(new Color(33, 45, 72));
        btn.setFocusPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_SUBTLE, 1),
                new EmptyBorder(8, 14, 8, 14)
        ));
        return btn;
    }

    private JButton createCompactButton(String text) {
        JButton btn = new JButton(text);
        btn.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        btn.setForeground(TEXT_PRIMARY);
        btn.setBackground(new Color(30, 41, 66));
        btn.setFocusPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_SUBTLE, 1),
                new EmptyBorder(4, 9, 4, 9)
        ));
        return btn;
    }

    private JCheckBox createCheckBox(String text, boolean checked) {
        JCheckBox cb = new JCheckBox(text, checked);
        cb.setOpaque(false);
        cb.setForeground(TEXT_PRIMARY);
        cb.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        cb.setFocusPainted(false);
        return cb;
    }

    private void styleSpinner(JSpinner spinner) {
        spinner.setPreferredSize(new Dimension(78, 30));
        JComponent editor = spinner.getEditor();
        if (editor instanceof JSpinner.DefaultEditor de) {
            de.getTextField().setBackground(BG_INPUT);
            de.getTextField().setForeground(TEXT_PRIMARY);
            de.getTextField().setCaretColor(ACCENT_EMERALD);
            de.getTextField().setFont(new Font("Consolas", Font.BOLD, 13));
        }
    }

    private void styleComboBox(JComboBox<RandomAlgorithm> combo) {
        combo.setBackground(BG_INPUT);
        combo.setForeground(TEXT_PRIMARY);
        combo.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        combo.setPreferredSize(new Dimension(400, 34));
        combo.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(
                    JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus
            ) {
                super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                setBackground(isSelected ? ACCENT_EMERALD_DARK : BG_INPUT);
                setForeground(TEXT_PRIMARY);
                setBorder(new EmptyBorder(4, 8, 4, 8));
                return this;
            }
        });
    }

    private static final class RoundedCard extends JPanel {
        private final Color fillColor;
        private final Color borderColor;
        private final int arc;

        RoundedCard(Color fillColor, Color borderColor, int arc) {
            this.fillColor = fillColor;
            this.borderColor = borderColor;
            this.arc = arc;
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            RoundRectangle2D shape = new RoundRectangle2D.Float(0.5f, 0.5f, getWidth() - 1f, getHeight() - 1f, arc, arc);
            g2.setColor(fillColor);
            g2.fill(shape);
            g2.setColor(borderColor);
            g2.draw(shape);
            g2.dispose();
            super.paintComponent(g);
        }
    }
}
