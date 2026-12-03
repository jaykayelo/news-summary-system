package com.summary.util;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * 上传文件转纯文本：.txt（UTF-8 / GBK 自动识别）与 .docx（读取 word/document.xml 中的段落）
 *
 * <p>旧版前端把 .docx 当文本读，得到的是 ZIP 乱码；这里在后端正确解析。
 * 不支持旧版 .doc（二进制格式），会提示另存为 .docx。
 */
public final class DocumentTextExtractor {

    /** 解压后 document.xml 最大 20MB，防 ZIP 炸弹 */
    static final long MAX_XML_BYTES = 20L * 1024 * 1024;

    private DocumentTextExtractor() {}

    public static String extract(String filename, byte[] data) {
        String name = filename == null ? "" : filename.toLowerCase();
        if (name.endsWith(".txt")) return decodeText(data);
        if (name.endsWith(".docx")) return docx(data);
        if (name.endsWith(".doc")) throw new IllegalArgumentException("暂不支持旧版 .doc，请另存为 .docx 后上传");
        throw new IllegalArgumentException("只支持 .txt 和 .docx 文件");
    }

    static String decodeText(byte[] data) {
        int off = (data.length >= 3 && (data[0] & 0xff) == 0xEF && (data[1] & 0xff) == 0xBB && (data[2] & 0xff) == 0xBF) ? 3 : 0;
        String utf8 = new String(data, off, data.length - off, StandardCharsets.UTF_8);
        if (!utf8.contains("\uFFFD")) return utf8.replace("\r\n", "\n");
        // Windows 记事本常见 GBK
        return new String(data, Charset.forName("GBK")).replace("\r\n", "\n");
    }

    static String docx(byte[] data) {
        byte[] xml = null;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(data))) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                if ("word/document.xml".equals(e.getName())) {
                    xml = readLimited(zip, MAX_XML_BYTES);
                    break;
                }
            }
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("无法读取 .docx 文件，请确认文件未损坏");
        }
        if (xml == null) throw new IllegalArgumentException("不是有效的 .docx 文件");

        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(true);
            // 禁止外部实体（XXE）
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            f.setFeature("http://xml.org/sax/features/external-general-entities", false);
            f.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            f.setXIncludeAware(false);
            f.setExpandEntityReferences(false);
            org.w3c.dom.Document doc = f.newDocumentBuilder().parse(new ByteArrayInputStream(xml));
            String w = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
            org.w3c.dom.NodeList paras = doc.getElementsByTagNameNS(w, "p");
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < paras.getLength(); i++) {
                StringBuilder line = new StringBuilder();
                collect(paras.item(i), w, line);
                String t = line.toString().trim();
                if (!t.isEmpty()) sb.append(t).append('\n');
            }
            return sb.toString().trim();
        } catch (Exception e) {
            throw new IllegalArgumentException("无法解析 .docx 内容");
        }
    }

    private static void collect(org.w3c.dom.Node node, String ns, StringBuilder out) {
        for (org.w3c.dom.Node c = node.getFirstChild(); c != null; c = c.getNextSibling()) {
            if (c.getNodeType() != org.w3c.dom.Node.ELEMENT_NODE) continue;
            if (!ns.equals(c.getNamespaceURI())) continue;
            String ln = c.getLocalName();
            if ("t".equals(ln)) out.append(c.getTextContent());
            else if ("tab".equals(ln)) out.append('\t');
            else if ("br".equals(ln) || "cr".equals(ln)) out.append('\n');
            else collect(c, ns, out);
        }
    }

    private static byte[] readLimited(InputStream in, long max) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        long total = 0;
        int n;
        while ((n = in.read(buf)) > 0) {
            total += n;
            if (total > max) throw new IllegalArgumentException("文档内容过大");
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }
}
