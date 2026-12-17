package info.openrocket.swing.gui.util;

import info.openrocket.core.arch.SystemInfo;
import info.openrocket.core.arch.SystemInfo.Platform;
import info.openrocket.core.l10n.L10N;
import info.openrocket.core.l10n.Translator;
import info.openrocket.core.logging.Markers;
import info.openrocket.core.startup.Application;
import info.openrocket.core.util.FileUtils;

import javax.imageio.ImageIO;
import javax.swing.JOptionPane;

import com.formdev.flatlaf.util.SystemFileChooser.FileFilter;
import com.formdev.flatlaf.util.SystemFileChooser.FileNameExtensionFilter;
import com.formdev.flatlaf.util.SystemFileChooser.PatternFilter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Component;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Locale;

/**
 * Helper methods related to user-initiated file manipulation.
 * <p>
 * These methods log the necessary information to the debug log.
*
 * @author Sampo Niskanen <sampo.niskanen@iki.fi>
 */
public final class FileHelper {
	private static final Logger log = LoggerFactory.getLogger(FileHelper.class);
	private static final Translator trans = Application.getTranslator();

	

	/** File filter for any rocket designs (*.ork, *.rkt, *.CDX1) */
	public static final FileFilter ALL_DESIGNS_FILTER =
			createFilter(trans.get("FileHelper.ALL_DESIGNS_FILTER"),
					"ork", "ork.gz", "rkt", "rkt.gz", "CDX1", "CDX1.gz");

	/** File filter for OpenRocket designs (*.ork) */
	public static final FileFilter OPENROCKET_DESIGN_FILTER =
			createFilter(trans.get("FileHelper.OPENROCKET_DESIGN_FILTER"), "ork", "ork.gz");

	/** File filter for RockSim designs (*.rkt) */
	public static final FileFilter ROCKSIM_DESIGN_FILTER =
			createFilter(trans.get("FileHelper.ROCKSIM_DESIGN_FILTER"), "rkt", "rkt.gz");

	/** File filter for RASAero II designs (*.CDX1) */
	public static final FileFilter RASAERO_DESIGN_FILTER =
			createFilter(trans.get("FileHelper.RASAERO_DESIGN_FILTER"), "CDX1", "CDX1.gz");

	/** File filter for RASAero II designs (*.CDX1) */
	public static final FileFilter WAVEFRONT_OBJ_FILTER =
			createFilter(trans.get("FileHelper.WAVEFRONT_OBJ_FILTER"), "obj");

	/** File filter for OpenRocket components and presets (*.orc) */
	public static final FileFilter OPEN_ROCKET_COMPONENT_FILTER =
			createFilter(trans.get("FileHelper.OPEN_ROCKET_COMPONENT_FILTER"), "orc", "orc.gz");

	/** File filter for PDF files (*.pdf) */
	public static final FileFilter PDF_FILTER =
			createFilter(trans.get("FileHelper.PDF_FILTER"), "pdf");

	/** File filter for CSV files (*.csv) */
	public static final FileFilter CSV_FILTER =
			createFilter(trans.get("FileHelper.CSV_FILTER"), "csv");

	/** File filter for PNG files (*.png) */
	public static final FileFilter PNG_FILTER =
			createFilter(trans.get("FileHelper.PNG_FILTER"), "png");

	/** File filter for CSV files (*.csv) */
	public static final FileFilter SVG_FILTER =
			createFilter(trans.get("FileHelper.SVG_FILTER"), "svg");

	/** File filter for XML files (*.xml) */
	public static final FileFilter XML_FILTER =
			createFilter(trans.get("FileHelper.XML_FILTER"), "xml");




	private FileHelper() {
		// Prevent instantiation
	}


	public static FileFilter getImageFileFilter() {
		String[] extensions = ImageIO.getReaderFileSuffixes();
		for (int i = 0; i < extensions.length; i++) {
			extensions[i] = extensions[i].toLowerCase(Locale.ENGLISH);
		}
		Arrays.sort(extensions);

		StringBuilder sb = new StringBuilder();
		sb.append(trans.get("FileHelper.IMAGES"));
		sb.append(" (");
		for (int i = 0; i < extensions.length; i++) {
			sb.append("*.").append(extensions[i]);
			if (i < extensions.length - 1) {
				sb.append("; ");
			}
		}
		sb.append(")");

		return createFilter(sb.toString(), extensions);
	}

	/**
	 * Create a file filter for the native file chooser.
	 * <p>
	 * Extension filters cannot match multipart extensions such as "ork.gz", so filters containing them are
	 * created as pattern filters. macOS does not support pattern filters, so there the multipart extensions
	 * are left out and those files can only be picked with the "All Files" filter.
	 *
	 * @param description	the description of the filter
	 * @param extensions	the extensions to accept, without preceding dot
	 * @return				the file filter
	 */
	public static FileFilter createFilter(String description, String... extensions) {
		boolean hasMultipartExtension = Arrays.stream(extensions).anyMatch(ext -> ext.indexOf('.') >= 0);
		if (!hasMultipartExtension) {
			return new FileNameExtensionFilter(description, extensions);
		}
		if (SystemInfo.getPlatform() == Platform.MAC_OS) {
			return new FileNameExtensionFilter(description,
					Arrays.stream(extensions).filter(ext -> ext.indexOf('.') < 0).toArray(String[]::new));
		}
		return new PatternFilter(description,
				Arrays.stream(extensions).map(ext -> "*." + ext).toArray(String[]::new));
	}


	/**
	 * Ensure that the provided file has a file extension.  If the file does not have
	 * any extension, append the provided extension to it.
	 *
	 * @param original		the original file
	 * @param extension		the extension to append if none exists (without preceding dot)
	 * @return				the resulting file
	 */
	public static File ensureExtension(File original, String extension) {

		if (original.getName().indexOf('.') < 0) {
			log.debug("File name does not contain extension, adding '" + extension + "'");
			String name = original.getAbsolutePath();
			name = name + "." + extension;
			return new File(name);
		}

		return original;
	}

	/**
	 * Ensure that the provided file has the given file extension.  This differs from ensureExtension in that this
	 * method guarantees that the file will have the extension, whereas ensureExtension only treats the extension
	 * as a default.
	 *
	 * @param original		the original file
	 * @param extension		the extension to guarantee (without preceding dot)
	 * @return				the resulting file
	 */
	public static File forceExtension(File original, String extension) {
		if ( original == null ) {
			return null;
		}
		int index = original.getName().lastIndexOf('.');
		String original_extension = "";
		if (index > 0) {
			original_extension = original.getName().substring(index + 1);
		}
		if (!original_extension.toLowerCase(Locale.ENGLISH).equals(extension.toLowerCase(Locale.ENGLISH))) {
			log.debug("File name does not contain extension, adding '" + extension + "'");
			String name = original.getAbsolutePath();
			if (extension.startsWith(".")) {
				name = name + extension;
			}
			else {
				name = name + "." + extension;
			}
			return new File(name);
		}

		return original;
	}


	/**
	 * Confirm that it is allowed to write to a file.  If the file exists,
	 * a confirmation dialog will be presented to the user to ensure overwriting is ok.
	 *
	 * @param file		the file that is going to be written.
	 * @param parent	the parent component for the dialog.
	 * @return			<code>true</code> to write, <code>false</code> to abort.
	 */
	public static boolean confirmWrite(File file, Component parent) {
		if (file.exists()) {
			log.info(Markers.USER_MARKER, "File " + file + " exists, confirming overwrite from user");
			int result = JOptionPane.showConfirmDialog(parent,
					L10N.replace(trans.get("error.fileExists.desc"), "{filename}", file.getName()),
					trans.get("error.fileExists.title"), JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
			if (result != JOptionPane.YES_OPTION) {
				log.info(Markers.USER_MARKER, "User decided not to overwrite the file");
				return false;
			}
			log.info(Markers.USER_MARKER, "User decided to overwrite the file");
		}
		return true;
	}


	/**
	 * Confirm that it is allowed to write to a file that was chosen in a save dialog.  The save dialog already
	 * asked whether the selected file may be overwritten, so the confirmation dialog is only shown if the file
	 * that is going to be written differs from the selection, e.g. because an extension was appended.
	 *
	 * @param file			the file that is going to be written.
	 * @param selectedFile	the file selected in the save dialog.
	 * @param parent		the parent component for the dialog.
	 * @return				<code>true</code> to write, <code>false</code> to abort.
	 */
	public static boolean confirmWrite(File file, File selectedFile, Component parent) {
		if (file.equals(selectedFile)) {
			return true;
		}
		return confirmWrite(file, parent);
	}


	/** Replace the destination only after the PNG writer has finished and closed its output. */
	public static void savePNG(BufferedImage image, File file) throws IOException {
		if (file.exists() && (!file.isFile() || !file.canWrite())) {
			throw new IOException("Cannot write to " + file);
		}
		File temporary = File.createTempFile("ORImage", ".tmp", file.getAbsoluteFile().getParentFile());
		try {
			if (!ImageIO.write(image, "png", temporary)) {
				throw new IOException("No PNG writer available");
			}
			FileUtils.replaceFile(temporary, file);
		} finally {
			Files.deleteIfExists(temporary.toPath());
		}
	}

	/**
	 * Display an error message to the user that writing a file failed.
	 *
	 * @param e			the I/O exception that caused the error.
	 * @param parent	the parent component for the dialog.
	 */
	public static void errorWriting(IOException e, Component parent) {

		log.warn("Error writing to file", e);
		JOptionPane.showMessageDialog(parent,
				new Object[] {
						trans.get("error.writing.desc"),
						e.getLocalizedMessage()
				}, trans.get("error.writing.title"), JOptionPane.ERROR_MESSAGE);

	}

}
