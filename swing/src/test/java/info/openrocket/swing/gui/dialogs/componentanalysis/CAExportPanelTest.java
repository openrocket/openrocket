package info.openrocket.swing.gui.dialogs.componentanalysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import info.openrocket.core.componentanalysis.CADataType;
import info.openrocket.core.rocketcomponent.Rocket;
import info.openrocket.core.rocketcomponent.RocketComponent;
import info.openrocket.swing.util.BaseTestCase;
import org.junit.jupiter.api.Test;

/**
 * Tests missing-component detection during component-analysis CSV export.
 */
class CAExportPanelTest extends BaseTestCase {

	@Test
	void selectedTypeWithRocketComponentIsNotReportedAsMissing() {
		Rocket rocket = new Rocket();
		CADataType[] types = new CADataType[] { CADataType.CP_X, CADataType.TOTAL_CD };
		boolean[] selected = new boolean[] { true, false };
		Map<CADataType, List<RocketComponent>> selectedComponents = Map.of(
				CADataType.CP_X, List.of(rocket),
				CADataType.TOTAL_CD, List.of()
		);

		List<CADataType> missing = CAExportPanel.findSelectedTypesWithNoComponents(types, selected, selectedComponents);

		assertTrue(missing.isEmpty());
	}

	@Test
	void selectedTypesWithEmptyOrNullComponentsAreReportedAsMissing() {
		Rocket rocket = new Rocket();
		CADataType[] types = new CADataType[] { CADataType.CP_X, CADataType.TOTAL_CD, CADataType.CNa };
		boolean[] selected = new boolean[] { true, true, true };
		Map<CADataType, List<RocketComponent>> selectedComponents = new HashMap<>();
		selectedComponents.put(CADataType.CP_X, List.of(rocket));
		selectedComponents.put(CADataType.TOTAL_CD, List.of());

		List<CADataType> missing = CAExportPanel.findSelectedTypesWithNoComponents(types, selected, selectedComponents);

		assertEquals(List.of(CADataType.TOTAL_CD, CADataType.CNa), missing);
	}

	@Test
	void unselectedTypeWithNoComponentsIsIgnored() {
		CADataType[] types = new CADataType[] { CADataType.CP_X, CADataType.TOTAL_CD };
		boolean[] selected = new boolean[] { false, false };
		Map<CADataType, List<RocketComponent>> selectedComponents = Map.of(
				CADataType.CP_X, List.of(),
				CADataType.TOTAL_CD, List.of()
		);

		List<CADataType> missing = CAExportPanel.findSelectedTypesWithNoComponents(types, selected, selectedComponents);

		assertTrue(missing.isEmpty());
	}
}
