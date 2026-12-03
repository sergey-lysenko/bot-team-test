package bot.shared.util;

import org.openqa.selenium.By;
import org.openqa.selenium.SearchContext;
import org.openqa.selenium.WebElement;
import works.lysenko.tree.Core;
import works.lysenko.util.func.ui.Descriptors;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static bot.shared.Locators.GRID_BODY_ROWS_CSS;
import static bot.shared.Locators.GRID_HEADER_TR_CSS;
import static bot.shared.Locators.GRID_TD_SLOT_CSS;
import static bot.shared.Locators.GRID_TH_SLOT_CSS;

/**
 * Fast zero-implicit-wait Vaadin {@code <vaadin-grid>} shadow-DOM slot reader.
 */
@SuppressWarnings({"ClassWithoutLogger", "MissingJavadoc", "UtilityClass", "WeakerAccess"})
public record GridHelper() {

    private static final String GRID_CELL_TAG = "vaadin-grid-cell-content";

    public record GridSnapshot(List<String> headers, List<Map<String, String>> rows) {
    }

    public static GridSnapshot readGrid(final Core scenario, final String gridLocator) {

        if (!scenario.isPresent(gridLocator, Duration.ZERO)) {
            return new GridSnapshot(List.of(), List.of());
        }

        return UiHelper.withZeroImplicitWait(() -> {
            final WebElement grid = scenario.find(gridLocator);
            final Map<String, WebElement> bySlot = mapCellsBySlot(grid);
            final SearchContext shadow = grid.getShadowRoot();

            final List<String> headers = extractHeaders(shadow, bySlot);
            final List<Map<String, String>> rows = new ArrayList<>();
            if (headers.isEmpty()) {
                return new GridSnapshot(headers, rows);
            }

            final List<WebElement> trList = shadow.findElements(By.cssSelector(Descriptors.get(GRID_BODY_ROWS_CSS)));
            for (final WebElement tr : trList) {
                final List<WebElement> tdSlots = tr.findElements(By.cssSelector(Descriptors.get(GRID_TD_SLOT_CSS)));
                if (tdSlots.isEmpty()) continue;

                final Map<String, String> row = new LinkedHashMap<>();
                final int count = Math.min(headers.size(), tdSlots.size());
                for (int col = 0; col < count; col++) {
                    final String header = headers.get(col);
                    if (header.isEmpty()) continue;
                    final String slotName = tdSlots.get(col).getAttribute("name");
                    final WebElement cell = bySlot.get(slotName);
                    row.put(header, readCellText(cell));
                }
                if (!row.isEmpty()) {
                    rows.add(row);
                }
            }
            return new GridSnapshot(headers, rows);
        });
    }

    private static List<String> extractHeaders(final SearchContext shadow, final Map<String, WebElement> bySlot) {

        final List<WebElement> headerRows = shadow.findElements(By.cssSelector(Descriptors.get(GRID_HEADER_TR_CSS)));
        List<String> bestHeaders = List.of();
        int bestNonEmpty = -1;

        for (final WebElement tr : headerRows) {
            final List<WebElement> thSlots = tr.findElements(By.cssSelector(Descriptors.get(GRID_TH_SLOT_CSS)));
            final List<String> current = new ArrayList<>();
            int nonEmpty = 0;
            for (final WebElement slot : thSlots) {
                final WebElement cell = bySlot.get(slot.getAttribute("name"));
                final String label = readCellText(cell);
                if (!label.isEmpty()) nonEmpty++;
                current.add(label);
            }
            if (nonEmpty > bestNonEmpty) {
                bestNonEmpty = nonEmpty;
                bestHeaders = current;
            }
        }
        return bestHeaders;
    }

    private static String readCellText(final WebElement cell) {

        if (null == cell) {
            return "";
        }
        final String visible = cell.getText();
        if (null != visible && !visible.isBlank()) {
            return visible.trim();
        }
        final String raw = cell.getDomProperty("textContent");
        return null == raw ? "" : raw.replaceAll("\\s+", " ").trim();
    }

    private static Map<String, WebElement> mapCellsBySlot(final WebElement grid) {

        final Map<String, WebElement> bySlot = new HashMap<>();
        final List<WebElement> cells = grid.findElements(By.tagName(GRID_CELL_TAG));
        for (final WebElement cell : cells) {
            final String slot = cell.getAttribute("slot");
            if (null != slot && !slot.isEmpty()) {
                bySlot.put(slot, cell);
            }
        }
        return bySlot;
    }
}
