package info.openrocket.swing.gui.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

import com.google.inject.AbstractModule;
import com.google.inject.Guice;
import com.google.inject.Injector;
import info.openrocket.core.arch.SystemInfo;
import info.openrocket.core.l10n.DebugTranslator;
import info.openrocket.core.l10n.Translator;
import info.openrocket.swing.ServicesForTesting;
import info.openrocket.swing.gui.util.EditDecalHelper.EditDecalHelperException;
import info.openrocket.swing.gui.watcher.WatchKey;
import info.openrocket.swing.gui.watcher.WatchService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests custom graphics editor process lifecycle handling in {@link EditDecalHelper}.
 */
public class EditDecalHelperTest {

	private EditDecalHelper helper;

	@BeforeEach
	public void setUpHelper() {
		Injector injector = Guice.createInjector(new AbstractModule() {
			@Override
			protected void configure() {
				bind(Translator.class).toInstance(new DebugTranslator(null));
				bind(SwingPreferences.class).to(ServicesForTesting.PreferencesForTesting.class);
				bind(WatchService.class).toInstance(w -> new WatchKey() {
					@Override
					public void cancel() {
					}
				});
			}
		});
		helper = injector.getInstance(EditDecalHelper.class);
	}

	/**
	 * Regression test for #3523: a custom graphics editor that stays open past the initial
	 * startup check must not be terminated by OpenRocket.
	 */
	@Test
	public void testLongRunningCustomEditorRemainsAlive() throws Exception {
		Process process = helper.launchCustomEditorProcess(javaCommand("sleep", "30000"));
		try {
			assertTrue(process.isAlive(), "Launched custom graphics editor should remain running");
		} finally {
			process.destroyForcibly();
			process.waitFor(5, TimeUnit.SECONDS);
		}
	}

	@Test
	public void testImmediatelyExitingZeroCustomEditorSucceeds() throws Exception {
		Process process = helper.launchCustomEditorProcess(javaCommand("exit", "0"));
		try {
			assertFalse(process.isAlive());
			assertEquals(0, process.exitValue());
		} finally {
			process.destroyForcibly();
		}
	}

	@Test
	public void testImmediatelyFailingCustomEditorThrows() {
		EditDecalHelperException ex = assertThrows(EditDecalHelperException.class,
				() -> helper.launchCustomEditorProcess(javaCommand("exit", "7")));
		assertTrue(ex.getCause() instanceof IllegalStateException);
		assertTrue(ex.getCause().getMessage().contains("7"));
	}

	private static List<String> javaCommand(String... stubArgs) throws Exception {
		String javaBin = ProcessHandle.current().info().command()
				.orElseGet(() -> Path.of(System.getProperty("java.home"), "bin",
						SystemInfo.getPlatform() == SystemInfo.Platform.WINDOWS ? "java.exe" : "java").toString());
		Path testClassesDir = Path.of(StubEditor.class.getProtectionDomain().getCodeSource().getLocation().toURI());
		List<String> command = new ArrayList<>();
		command.add(javaBin);
		command.add("-cp");
		command.add(testClassesDir.toString());
		command.add(StubEditor.class.getName());
		command.addAll(Arrays.asList(stubArgs));
		return command;
	}

	public static final class StubEditor {
		public static void main(String[] args) throws Exception {
			if (args.length < 2) {
				System.exit(2);
			}
			if ("sleep".equals(args[0])) {
				System.out.println("StubEditor started");
				System.err.println("StubEditor stderr");
				Thread.sleep(Long.parseLong(args[1]));
				return;
			}
			if ("exit".equals(args[0])) {
				System.exit(Integer.parseInt(args[1]));
			}
			System.exit(2);
		}
	}
}
