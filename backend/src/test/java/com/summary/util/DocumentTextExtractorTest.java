package com.summary.util;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 第3项：docx / txt 上传解析 */
class DocumentTextExtractorTest {

    static byte[] docx(String documentXml) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bos)) {
            zip.putNextEntry(new ZipEntry("[Content_Types].xml"));
            zip.write("<Types/>".getBytes(StandardCharsets.UTF_8));
            zip.putNextEntry(new ZipEntry("word/document.xml"));
            zip.write(documentXml.getBytes(StandardCharsets.UTF_8));
        }
        return bos.toByteArray();
    }

    @Test
    void docxParagraphsAndRunsAreExtracted() throws Exception {
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>"
                + "<w:p><w:r><w:t>第一段</w:t></w:r><w:r><w:t xml:space=\"preserve\">，继续。</w:t></w:r></w:p>"
                + "<w:p></w:p>"
                + "<w:p><w:r><w:t>第二段。</w:t></w:r></w:p>"
                + "</w:body></w:document>";
        assertThat(DocumentTextExtractor.extract("新闻.DOCX", docx(xml))).isEqualTo("第一段，继续。\n第二段。");
    }

    @Test
    void doctypeIsRejected() throws Exception {
        String xxe = "<?xml version=\"1.0\"?><!DOCTYPE x [<!ENTITY e SYSTEM \"file:///etc/passwd\">]>"
                + "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body><w:p><w:r><w:t>&e;</w:t></w:r></w:p></w:body></w:document>";
        assertThatThrownBy(() -> DocumentTextExtractor.extract("a.docx", docx(xxe))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void notAZipOrOldDocIsRejected() {
        assertThatThrownBy(() -> DocumentTextExtractor.extract("a.docx", "plain".getBytes())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> DocumentTextExtractor.extract("a.doc", new byte[10])).hasMessageContaining(".docx");
        assertThatThrownBy(() -> DocumentTextExtractor.extract("a.pdf", new byte[10])).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void txtUtf8BomAndGbkAreDecoded() {
        byte[] bom = new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF, (byte) 0xE6, (byte) 0x96, (byte) 0xB0};
        assertThat(DocumentTextExtractor.extract("a.txt", bom)).isEqualTo("新");
        assertThat(DocumentTextExtractor.extract("a.txt", "新闻摘要".getBytes(Charset.forName("GBK")))).isEqualTo("新闻摘要");
    }
}
