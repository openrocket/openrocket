package info.openrocket.swing.gui.print;

import com.itextpdf.text.pdf.PdfReader;
import info.openrocket.core.document.OpenRocketDocument;
import info.openrocket.core.document.OpenRocketDocumentFactory;
import info.openrocket.core.util.TestRockets;
import info.openrocket.swing.util.BaseTestCase;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PrintControllerTest extends BaseTestCase {
	@Test
	void reportCanBeReadAfterTheStreamCloses() throws IOException {
		ByteArrayOutputStream output = new ByteArrayOutputStream();
		print(output);
		String pdf = output.toString(StandardCharsets.ISO_8859_1);
		assertEquals(pdf.indexOf("startxref"), pdf.lastIndexOf("startxref"));
		PdfReader reader = new PdfReader(output.toByteArray());
		try {
			assertTrue(reader.getNumberOfPages() > 0);
		} finally {
			reader.close();
		}
	}

	@Test
	void reportsWriteFailure() {
		AtomicInteger written = new AtomicInteger();
		OutputStream output = new OutputStream() {
			@Override
			public void write(int b) throws IOException {
				if (written.incrementAndGet() > 300) {
					throw new IOException("Output full");
				}
			}
		};
		assertThrows(IOException.class, () -> print(output));
		assertTrue(written.get() > 300);
	}

	@Test
	void reportsTransientMidStreamWriteFailureDuringImageSerialization() {
		AtomicInteger written = new AtomicInteger();
		AtomicBoolean threwOnce = new AtomicBoolean();
		OutputStream output = new OutputStream() {
			@Override
			public void write(int b) throws IOException {
				if (written.incrementAndGet() > 300 && threwOnce.compareAndSet(false, true)) {
					throw new IOException("Transient disk quota error");
				}
			}
		};
		assertThrows(IOException.class, () -> print(output));
		assertTrue(threwOnce.get());
	}

	@Test
	void reportsCloseFailure() {
		ByteArrayOutputStream output = new ByteArrayOutputStream() {
			@Override
			public void close() throws IOException {
				throw new IOException("Could not close");
			}
		};
		assertThrows(IOException.class, () -> print(output));
		assertTrue(output.size() > 0);
	}

	private void print(OutputStream output) throws IOException {
		OpenRocketDocument document = OpenRocketDocumentFactory.createDocumentFromRocket(TestRockets.makeEstesAlphaIII());
		PrintableContext context = new PrintableContext();
		context.add(0, OpenRocketPrintable.PARTS_DETAIL);
		new PrintController().print(document, context.iterator(), output, new PrintSettings(), 0, false);
	}
}
