use crate::error::AppError;
use encoding_rs::GBK;
use quick_xml::events::Event;
use quick_xml::Reader;
use std::io::{Cursor, Read};

const MAX_XML_BYTES: u64 = 20 * 1024 * 1024;

pub fn extract(filename: &str, data: &[u8]) -> Result<String, AppError> {
    let name = filename.to_lowercase();
    if name.ends_with(".txt") {
        return Ok(decode_text(data));
    }
    if name.ends_with(".docx") {
        return docx(data);
    }
    if name.ends_with(".doc") {
        return Err(AppError::bad("暂不支持旧版 .doc，请另存为 .docx 后上传"));
    }
    Err(AppError::bad("只支持 .txt 和 .docx 文件"))
}

pub fn decode_text(data: &[u8]) -> String {
    let off = if data.len() >= 3 && data[0] == 0xEF && data[1] == 0xBB && data[2] == 0xBF { 3 } else { 0 };
    let utf8 = String::from_utf8_lossy(&data[off..]);
    if !utf8.contains('\u{FFFD}') {
        return utf8.replace("\r\n", "\n");
    }
    let (s, _, _) = GBK.decode(data);
    s.replace("\r\n", "\n")
}

fn docx(data: &[u8]) -> Result<String, AppError> {
    let mut zip = zip::ZipArchive::new(Cursor::new(data)).map_err(|_| AppError::bad("无法读取 .docx 文件，请确认文件未损坏"))?;
    let mut file = zip.by_name("word/document.xml").map_err(|_| AppError::bad("不是有效的 .docx 文件"))?;
    if file.size() > MAX_XML_BYTES {
        return Err(AppError::bad("文档内容过大"));
    }
    let mut xml = Vec::new();
    file.read_to_end(&mut xml).map_err(|_| AppError::bad("无法读取 .docx 文件，请确认文件未损坏"))?;
    if xml.len() as u64 > MAX_XML_BYTES {
        return Err(AppError::bad("文档内容过大"));
    }
    parse_document_xml(&xml)
}

fn parse_document_xml(xml: &[u8]) -> Result<String, AppError> {
    let raw = String::from_utf8_lossy(xml);
    if raw.contains("<!DOCTYPE") || raw.contains("<!ENTITY") {
        return Err(AppError::bad("无法解析 .docx 内容"));
    }
    let mut reader = Reader::from_str(&raw);
    reader.config_mut().trim_text(false);
    let mut paragraphs: Vec<String> = Vec::new();
    let mut current = String::new();
    let mut in_t = false;
    let mut buf = Vec::new();
    loop {
        match reader.read_event_into(&mut buf) {
            Ok(Event::Start(e)) | Ok(Event::Empty(e)) => {
                let name = e.local_name();
                let n = name.as_ref();
                if n == b"p" {
                    current.clear();
                } else if n == b"t" {
                    in_t = true;
                } else if n == b"tab" {
                    current.push('\t');
                } else if n == b"br" || n == b"cr" {
                    current.push('\n');
                }
            }
            Ok(Event::End(e)) => {
                let n = e.local_name();
                if n.as_ref() == b"t" {
                    in_t = false;
                } else if n.as_ref() == b"p" {
                    let t = current.trim();
                    if !t.is_empty() {
                        paragraphs.push(t.to_string());
                    }
                    current.clear();
                }
            }
            Ok(Event::Text(t)) => {
                if in_t {
                    if let Ok(s) = t.unescape() {
                        current.push_str(&s);
                    }
                }
            }
            Ok(Event::Eof) => break,
            Err(_) => return Err(AppError::bad("无法解析 .docx 内容")),
            _ => {}
        }
        buf.clear();
    }
    Ok(paragraphs.join("\n"))
}
