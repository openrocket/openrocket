package info.openrocket.core.file.openrocket;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.google.inject.AbstractModule;
import com.google.inject.Guice;
import com.google.inject.Module;
import com.google.inject.util.Modules;

import info.openrocket.core.ServicesForTesting;
import info.openrocket.core.database.ComponentPresetDao;
import info.openrocket.core.database.motor.MotorDatabase;
import info.openrocket.core.document.OpenRocketDocument;
import info.openrocket.core.document.StorageOptions;
import info.openrocket.core.file.GeneralRocketLoader;
import info.openrocket.core.logging.ErrorSet;
import info.openrocket.core.logging.WarningSet;
import info.openrocket.core.plugin.PluginModule;
import info.openrocket.core.simulation.customexpression.CustomExpression;
import info.openrocket.core.startup.Application;
import info.openrocket.core.util.TestRockets;

/**
 * Custom expressions are user free text and must survive a save/load round trip unchanged.
 */
public class CustomExpressionRoundTripTest {

	@BeforeAll
	public static void setup() {
		Module dbOverrides = new AbstractModule() {
			@Override
			protected void configure() {
				bind(ComponentPresetDao.class).toProvider(new OpenRocketSaverTest.EmptyComponentDbProvider());
				bind(MotorDatabase.class).toProvider(new OpenRocketSaverTest.MotorDbProvider());
			}
		};
		Application.setInjector(Guice.createInjector(
				Modules.override(new ServicesForTesting()).with(dbOverrides), new PluginModule()));
	}

	/**
	 * XML markup characters in any field of a custom expression must be escaped when saving. Before this
	 * was done, a name such as "Drag & lift" made the whole design file unreadable.
	 */
	@ParameterizedTest
	@ValueSource(strings = { "Plain", "Drag & lift", "a<b", "a>b", "\"quoted\"", "it's", "&amp; literal" })
	public void testCustomExpressionFieldsRoundTrip(String text) throws Exception {
		OpenRocketDocument doc = TestRockets.makeTestRocket_v105_withCustomExpression();
		CustomExpression exp = doc.getCustomExpressions().get(0);
		exp.setName("Name " + text);
		exp.setSymbol("S" + text);
		exp.setUnit("u" + text);
		exp.setExpression("m + 1 /* " + text + " */");

		ByteArrayOutputStream out = new ByteArrayOutputStream();
		new OpenRocketSaver().save(out, doc, new StorageOptions(), new WarningSet(), new ErrorSet());
		OpenRocketDocument loaded = new GeneralRocketLoader((java.io.File) null)
				.load(new ByteArrayInputStream(out.toByteArray()), "expression.ork");

		List<CustomExpression> expressions = loaded.getCustomExpressions();
		assertEquals(1, expressions.size());
		CustomExpression read = expressions.get(0);
		assertEquals("Name " + text, read.getName());
		assertEquals("S" + text, read.getSymbol());
		assertEquals("u" + text, read.getUnit());
		assertEquals("m + 1 /* " + text + " */", read.getExpressionString());
	}
}
