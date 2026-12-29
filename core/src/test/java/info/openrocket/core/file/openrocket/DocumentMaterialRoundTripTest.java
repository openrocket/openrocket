package info.openrocket.core.file.openrocket;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import info.openrocket.core.database.Database;
import info.openrocket.core.document.OpenRocketDocument;
import info.openrocket.core.document.OpenRocketDocumentFactory;
import info.openrocket.core.document.StorageOptions;
import info.openrocket.core.file.GeneralRocketLoader;
import info.openrocket.core.logging.ErrorSet;
import info.openrocket.core.logging.WarningSet;
import info.openrocket.core.material.Material;
import info.openrocket.core.util.BaseTestCase;

/**
 * Materials stored in the document have user-entered names, which must survive a save/load round trip unchanged.
 */
public class DocumentMaterialRoundTripTest extends BaseTestCase {

	/**
	 * XML markup characters in a material name must be escaped when saving. Before this was done, a name such
	 * as "Carbon & Kevlar" made the whole design file unreadable.
	 */
	@ParameterizedTest
	@ValueSource(strings = { "Plain", "Carbon & Kevlar", "a<b", "a>b", "\"quoted\"", "it's", "&amp; literal" })
	public void testDocumentMaterialNameRoundTrips(String name) throws Exception {
		OpenRocketDocument doc = OpenRocketDocumentFactory.createNewRocket();
		doc.getDocumentPreferences().addMaterial(
				Material.newMaterial(Material.Type.BULK, name, 1500, true, true));

		ByteArrayOutputStream out = new ByteArrayOutputStream();
		new OpenRocketSaver().save(out, doc, new StorageOptions(), new WarningSet(), new ErrorSet());
		OpenRocketDocument loaded = new GeneralRocketLoader((java.io.File) null)
				.load(new ByteArrayInputStream(out.toByteArray()), "material.ork");

		Database<Material> materials = loaded.getDocumentPreferences().getBulkMaterials();
		assertEquals(1, materials.size());
		assertEquals(name, materials.get(0).getName());
		assertEquals(1500, materials.get(0).getDensity(), 1e-9);
	}
}
