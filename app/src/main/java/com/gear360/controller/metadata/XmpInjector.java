package com.gear360.controller.metadata;

import android.util.Log;
import androidx.exifinterface.media.ExifInterface;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Injects GPano XMP metadata into a JPEG file so that photo viewers
 * recognize it as an equirectangular 360° photo.
 *
 * Works at the byte level: inserts an APP1 marker segment containing
 * the XMP namespace and GPano XML right after the SOI marker.
 */
public class XmpInjector {

    private static final String TAG = "XmpInjector";
    private static final byte[] XMP_NAMESPACE = "http://ns.adobe.com/xap/1.0/\0".getBytes(StandardCharsets.US_ASCII);

    public static void inject(File jpegFile) throws IOException {
        // Read image dimensions
        ExifInterface exif = new ExifInterface(jpegFile);
        int width = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0);
        int height = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0);

        // Fallback: decode JPEG header for dimensions if EXIF is missing them
        if (width == 0 || height == 0) {
            android.graphics.BitmapFactory.Options opts = new android.graphics.BitmapFactory.Options();
            opts.inJustDecodeBounds = true;
            android.graphics.BitmapFactory.decodeFile(jpegFile.getAbsolutePath(), opts);
            width = opts.outWidth;
            height = opts.outHeight;
        }

        if (width == 0 || height == 0) {
            Log.e(TAG, "Cannot determine image dimensions, skipping XMP injection");
            return;
        }

        // Build GPano XMP
        String xmpXml = buildGPanoXmp(width, height);
        byte[] xmpBytes = xmpXml.getBytes(StandardCharsets.UTF_8);

        // Read entire JPEG
        byte[] jpeg = readFile(jpegFile);
        if (jpeg.length < 2 || (jpeg[0] & 0xFF) != 0xFF || (jpeg[1] & 0xFF) != 0xD8) {
            throw new IOException("Not a valid JPEG file");
        }

        // Build the new APP1 segment
        // Segment: FF E1 [2-byte length] [namespace] [xmp xml]
        int payloadLength = 2 + XMP_NAMESPACE.length + xmpBytes.length;
        byte[] app1 = new byte[2 + payloadLength];
        app1[0] = (byte) 0xFF;
        app1[1] = (byte) 0xE1;
        app1[2] = (byte) ((payloadLength >> 8) & 0xFF);
        app1[3] = (byte) (payloadLength & 0xFF);
        System.arraycopy(XMP_NAMESPACE, 0, app1, 4, XMP_NAMESPACE.length);
        System.arraycopy(xmpBytes, 0, app1, 4 + XMP_NAMESPACE.length, xmpBytes.length);

        // Build output: SOI + new APP1 + rest of file (skipping any existing XMP APP1)
        ByteArrayOutputStream out = new ByteArrayOutputStream(jpeg.length + app1.length);
        // Write SOI
        out.write(jpeg, 0, 2);
        // Write new XMP APP1
        out.write(app1);
        // Copy rest of original, removing any existing XMP APP1
        int offset = 2;
        while (offset < jpeg.length - 1) {
            if ((jpeg[offset] & 0xFF) != 0xFF) break;
            int marker = jpeg[offset + 1] & 0xFF;

            // Non-parametric markers (e.g., SOI, padding FFs)
            if (marker == 0xFF || marker == 0x00 || marker == 0xD8) {
                out.write(jpeg[offset]);
                offset++;
                continue;
            }

            // SOS marker (0xDA) — rest is entropy-coded data, copy verbatim
            if (marker == 0xDA) {
                out.write(jpeg, offset, jpeg.length - offset);
                break;
            }

            // Parametric marker: read length
            if (offset + 3 >= jpeg.length) break;
            int segLen = ((jpeg[offset + 2] & 0xFF) << 8) | (jpeg[offset + 3] & 0xFF);
            int totalSegLen = 2 + segLen; // marker (2) + length field + payload

            // Skip existing XMP APP1 segments
            if (marker == 0xE1 && isXmpSegment(jpeg, offset + 4, segLen - 2)) {
                Log.d(TAG, "Removing existing XMP APP1 at offset " + offset);
                offset += totalSegLen;
                continue;
            }

            // Copy this segment as-is
            out.write(jpeg, offset, totalSegLen);
            offset += totalSegLen;
        }

        // Write to temp file, then atomic rename
        File tmp = new File(jpegFile.getParent(), jpegFile.getName() + ".tmp");
        FileOutputStream fos = new FileOutputStream(tmp);
        fos.write(out.toByteArray());
        fos.close();

        if (!tmp.renameTo(jpegFile)) {
            // Fallback: overwrite directly
            fos = new FileOutputStream(jpegFile);
            fos.write(out.toByteArray());
            fos.close();
            tmp.delete();
        }

        Log.i(TAG, "XMP injected: " + width + "x" + height);
    }

    private static String buildGPanoXmp(int width, int height) {
        return "<?xpacket begin='\uFEFF' id='W5M0MpCehiHzreSzNTczkc9d'?>\n" +
                "<x:xmpmeta xmlns:x=\"adobe:ns:meta/\">\n" +
                "  <rdf:RDF xmlns:rdf=\"http://www.w3.org/1999/02/22-rdf-syntax-ns#\">\n" +
                "    <rdf:Description rdf:about=\"\"\n" +
                "      xmlns:GPano=\"http://ns.google.com/photos/1.0/panorama/\">\n" +
                "      <GPano:UsePanoramaViewer>True</GPano:UsePanoramaViewer>\n" +
                "      <GPano:ProjectionType>equirectangular</GPano:ProjectionType>\n" +
                "      <GPano:CroppedAreaLeftPixels>0</GPano:CroppedAreaLeftPixels>\n" +
                "      <GPano:CroppedAreaTopPixels>0</GPano:CroppedAreaTopPixels>\n" +
                "      <GPano:CroppedAreaImageWidthPixels>" + width + "</GPano:CroppedAreaImageWidthPixels>\n" +
                "      <GPano:CroppedAreaImageHeightPixels>" + height + "</GPano:CroppedAreaImageHeightPixels>\n" +
                "      <GPano:FullPanoWidthPixels>" + width + "</GPano:FullPanoWidthPixels>\n" +
                "      <GPano:FullPanoHeightPixels>" + height + "</GPano:FullPanoHeightPixels>\n" +
                "    </rdf:Description>\n" +
                "  </rdf:RDF>\n" +
                "</x:xmpmeta>\n" +
                "<?xpacket end='w'?>";
    }

    private static boolean isXmpSegment(byte[] data, int offset, int length) {
        if (length < XMP_NAMESPACE.length) return false;
        for (int i = 0; i < XMP_NAMESPACE.length; i++) {
            if (offset + i >= data.length) return false;
            if (data[offset + i] != XMP_NAMESPACE[i]) return false;
        }
        return true;
    }

    private static byte[] readFile(File file) throws IOException {
        byte[] data = new byte[(int) file.length()];
        try (FileInputStream fis = new FileInputStream(file)) {
            int offset = 0;
            while (offset < data.length) {
                int n = fis.read(data, offset, data.length - offset);
                if (n <= 0) break;
                offset += n;
            }
        }
        return data;
    }
}
