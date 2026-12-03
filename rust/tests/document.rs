use news_summary_system::util::document::extract;
use std::io::{Cursor, Write};
use zip::{CompressionMethod, ZipWriter, write::SimpleFileOptions};

fn docx(document_xml: &str) -> Vec<u8> {
    let mut buf = Cursor::new(Vec::new());
    {
        let mut zip = ZipWriter::new(&mut buf);
        let opts = SimpleFileOptions::default().compression_method(CompressionMethod::Stored);
        zip.start_file("[Content_Types].xml", opts).unwrap();
        zip.write_all(b"<Types/>").unwrap();
        zip.start_file("word/document.xml", opts).unwrap();
        zip.write_all(document_xml.as_bytes()).unwrap();
        zip.finish().unwrap();
    }
    buf.into_inner()
}

#[test]
fn docx_paragraphs_and_runs_are_extracted() {
    let xml = r#"<?xml version="1.0" encoding="UTF-8"?><w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body><w:p><w:r><w:t>第一段</w:t></w:r><w:r><w:t xml:space="preserve">，继续。</w:t></w:r></w:p><w:p></w:p><w:p><w:r><w:t>第二段。</w:t></w:r></w:p></w:body></w:document>"#;
    assert_eq!(extract("新闻.DOCX", &docx(xml)).unwrap(), "第一段，继续。\n第二段。");
}

#[test]
fn doctype_is_rejected() {
    let xxe = r#"<?xml version="1.0"?><!DOCTYPE x [<!ENTITY e SYSTEM "file:///etc/passwd">]><w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body><w:p><w:r><w:t>&e;</w:t></w:r></w:p></w:body></w:document>"#;
    assert!(extract("a.docx", &docx(xxe)).is_err());
}

#[test]
fn not_a_zip_or_old_doc_is_rejected() {
    assert!(extract("a.docx", b"plain").is_err());
    let e = extract("a.doc", &[0;10]).unwrap_err();
    assert!(e.message.contains(".docx"));
    assert!(extract("a.pdf", &[0;10]).is_err());
}

#[test]
fn txt_utf8_bom_and_gbk_are_decoded() {
    let bom = [0xEF,0xBB,0xBF,0xE6,0x96,0xB0];
    assert_eq!(extract("a.txt", &bom).unwrap(), "新");
    let (enc, _, _) = encoding_rs::GBK.encode("新闻摘要");
    assert_eq!(extract("a.txt", &enc).unwrap(), "新闻摘要");
}
