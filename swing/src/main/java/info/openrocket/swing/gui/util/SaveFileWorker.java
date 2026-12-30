package info.openrocket.swing.gui.util;

import java.io.File;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import javax.swing.SwingWorker;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import info.openrocket.core.document.OpenRocketDocument;
import info.openrocket.core.document.StorageOptions;
import info.openrocket.core.file.GeneralRocketSaver;
import info.openrocket.core.file.GeneralRocketSaver.SavingProgress;

public class SaveFileWorker extends SwingWorker<Void, Void> {
	private static final Logger log = LoggerFactory.getLogger(SaveFileWorker.class);

	private enum State {
		/**
		 * Preview rendering or temporary-file writing is still in progress;
		 * {@link #cancelSave()} can abort before the destination file is touched.
		 */
		CANCELLABLE,
		/**
		 * Cancellation was accepted before commit; any temporary file is discarded
		 * and the destination file is left untouched.
		 */
		CANCELLED,
		/**
		 * Destination replacement has started or the worker has exited;
		 * {@link #cancelSave()} is refused so callers wait for the actual outcome.
		 */
		COMMITTING_OR_DONE
	}

	private final OpenRocketDocument document;
	private final File file;
	private final GeneralRocketSaver saver;
	private final AtomicReference<State> state = new AtomicReference<>(State.CANCELLABLE);
	private final Supplier<byte[]> previewRenderer;
	private final Supplier<byte[]> thumbnailRenderer;

	public SaveFileWorker(OpenRocketDocument document, File file, GeneralRocketSaver saver) {
		this(document, file, saver, null, null);
	}

	public SaveFileWorker(OpenRocketDocument document, File file, GeneralRocketSaver saver,
			Supplier<byte[]> previewRenderer, Supplier<byte[]> thumbnailRenderer) {
		this.document = document;
		this.file = file;
		this.saver = saver;
		this.previewRenderer = previewRenderer;
		this.thumbnailRenderer = thumbnailRenderer;
	}

	/** Cancellation and replacement must not both succeed. */
	public boolean cancelSave() {
		if (!state.compareAndSet(State.CANCELLABLE, State.CANCELLED)) {
			return false;
		}
		cancel(true);
		return true;
	}

	private boolean isCancelRequested() {
		return isCancelled() || state.get() == State.CANCELLED;
	}

	@Override
	protected Void doInBackground() throws Exception {
		try {
			// A cancelled preview may finish after the next save has already started.
			StorageOptions options = document.getDefaultStorageOptions().clone();

			// Render the file preview and thumbnail off the EDT, at the same time: their 3D renders take turns on the 3D
			// view's render thread, but processing and encoding the images overlaps. A design that cannot be rendered is
			// still saved, just without the image.
			CompletableFuture<byte[]> preview = previewRenderer == null ? null
					: CompletableFuture.supplyAsync(previewRenderer);
			if (thumbnailRenderer != null && !isCancelRequested()) {
				try {
					options.setThumbnailImage(thumbnailRenderer.get());
				} catch (RuntimeException e) {
					log.warn("Could not render the file thumbnail", e);
					options.clearThumbnailImage();
				}
			}
			if (preview != null && !isCancelRequested()) {
				try {
					options.setPreviewImage(preview.join());
				} catch (CompletionException e) {
					log.warn("Could not render the file preview", e.getCause());
					options.clearPreviewImage();
				}
			}

			if (isCancelRequested()) {
				return null;
			}

			saver.save(file, document, options, new SavingProgress() {
				@Override
				public void setProgress(int progress) {
					SaveFileWorker.this.setProgress(progress);
				}

				@Override
				public boolean beginCommit() {
					return !isCancelRequested() && state.compareAndSet(State.CANCELLABLE, State.COMMITTING_OR_DONE);
				}
			});
			return null;
		} finally {
			state.compareAndSet(State.CANCELLABLE, State.COMMITTING_OR_DONE);
		}
	}

}
