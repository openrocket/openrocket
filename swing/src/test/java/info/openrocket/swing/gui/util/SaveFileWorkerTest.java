package info.openrocket.swing.gui.util;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import info.openrocket.core.document.OpenRocketDocumentFactory;
import info.openrocket.core.file.GeneralRocketSaver;
import info.openrocket.swing.util.BaseTestCase;

class SaveFileWorkerTest extends BaseTestCase {
	@TempDir
	Path directory;

	@ParameterizedTest
	@ValueSource(booleans = { true, false })
	void cancellingDuringPreviewDoesNotWriteAfterThePreviewFinishes(boolean existing) throws Exception {
		Path file = directory.resolve("design.ork");
		byte[] original = { 1, 2, 3 };
		if (existing) {
			Files.write(file, original);
		}
		var document = OpenRocketDocumentFactory.createNewRocket();
		var rendering = new CountDownLatch(1);
		var preview = new CompletableFuture<byte[]>();
		var worker = new SaveFileWorker(document, file.toFile(), new GeneralRocketSaver(), () -> {
			rendering.countDown();
			return preview.join();
		}, null);

		// A cancelled SwingWorker reports done before doInBackground has actually returned.
		Thread thread = new Thread(worker);
		thread.start();
		try {
			assertTrue(rendering.await(5, TimeUnit.SECONDS));
			assertTrue(worker.cancelSave());
		} finally {
			preview.complete(new byte[] { 4, 5 });
			thread.join(5000);
		}
		assertFalse(thread.isAlive());
		if (existing) {
			assertArrayEquals(original, Files.readAllBytes(file));
		} else {
			assertFalse(Files.exists(file));
		}
		assertNull(document.getDefaultStorageOptions().getPreviewImage());
	}

	@Test
	void cancellingAfterWritingTheTemporaryFilePreservesTheOriginal() throws Exception {
		Path file = Files.writeString(directory.resolve("design.ork"), "original");
		var document = OpenRocketDocumentFactory.createNewRocket();
		var progress = new GeneralRocketSaver.SavingProgress() {
			@Override
			public void setProgress(int progress) {
			}

			@Override
			public boolean beginCommit() {
				return false;
			}
		};
		assertThrows(CancellationException.class,
				() -> new GeneralRocketSaver().save(file.toFile(), document, progress));
		assertEquals("original", Files.readString(file));
		try (var files = Files.list(directory)) {
			assertTrue(files.allMatch(file::equals));
		}
	}

	@Test
	void cancelSaveReturnsTrueEvenIfWorkerAbortsAtCommitBoundaryBeforeFutureCancel() throws Exception {
		Path file = Files.writeString(directory.resolve("design.ork"), "original");
		var reachedSave = new CountDownLatch(1);
		var proceedToCommit = new CountDownLatch(1);
		var saver = new GeneralRocketSaver() {
			@Override
			public void saveAllPartsZipFile(java.io.OutputStream output,
					info.openrocket.core.document.OpenRocketDocument doc,
					info.openrocket.core.document.StorageOptions opts,
					java.util.Set<info.openrocket.core.appearance.DecalImage> decals)
					throws java.io.IOException, info.openrocket.core.util.DecalNotFoundException {
				super.saveAllPartsZipFile(output, doc, opts, decals);
				reachedSave.countDown();
				try {
					assertTrue(proceedToCommit.await(5, TimeUnit.SECONDS));
				} catch (InterruptedException ignored) {
					Thread.currentThread().interrupt();
				}
			}
		};
		var worker = new SaveFileWorker(OpenRocketDocumentFactory.createNewRocket(), file.toFile(), saver);
		Thread thread = new Thread(worker);
		thread.start();
		assertTrue(reachedSave.await(5, TimeUnit.SECONDS));
		assertTrue(worker.cancelSave());
		proceedToCommit.countDown();
		thread.join(5000);
		assertFalse(thread.isAlive());
		assertEquals("original", Files.readString(file));
	}

	@Test
	void successfulSaveCannotBeCancelledAfterReplacement() throws Exception {
		Path file = directory.resolve("design.ork");
		var worker = new SaveFileWorker(OpenRocketDocumentFactory.createNewRocket(), file.toFile(),
				new GeneralRocketSaver());
		worker.execute();
		worker.get(5, TimeUnit.SECONDS);
		assertFalse(worker.cancelSave());
		assertTrue(Files.size(file) > 0);
	}
}
