package cn.zhuatech.reportdesk;

import java.io.*;
import java.security.*;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;
import org.springframework.web.multipart.MultipartFile;

record ReportFile(
    String phone, String name, String ext, String title, String digest, byte[] bytes) {
  static final Pattern PHONE = Pattern.compile("(?<![0-9])1[3-9][0-9]{9}(?![0-9])");

  static String recipient(String name, String input) {
    var m = PHONE.matcher(name);
    String phone = input.strip();
    while (m.find()) {
      if (!phone.isEmpty() && !phone.equals(m.group())) throw new Problem("文件名与收件手机号冲突，请核对");
      phone = m.group();
    }
    if (!PHONE.matcher(phone).matches()) throw new Problem("请填写 11 位收件手机号");
    return phone;
  }

  static ReportFile read(MultipartFile file, String phone) {
    String name = Objects.toString(file.getOriginalFilename(), "");
    if (name.length() > 160
        || !name.matches("[^/\\\\:\\p{Cntrl}\\p{Cf}]+\\.[A-Za-z0-9]+")
        || file.isEmpty()
        || file.getSize() > 8388608) throw new Problem("请检查文件名和大小，每份限 8 MiB");
    String ext = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    phone = recipient(name, phone);
    String title =
        name.substring(0, name.lastIndexOf('.'))
            .replace(phone, "")
            .replaceAll("^[-_ ]+|[-_ ]+$", "");
    if (title.isBlank()) title = "质检报告";
    if (title.length() > 100) throw new Problem("报告名称超过 100 字");
    try {
      byte[] b = file.getBytes();
      String prefix = HexFormat.of().formatHex(b, 0, Math.min(b.length, 8));
      boolean valid =
          switch (ext) {
            case "jpg", "jpeg" -> prefix.startsWith("ffd8ff") && b.length > 12;
            case "png" -> prefix.equals("89504e470d0a1a0a") && b.length > 24;
            case "pdf" -> prefix.startsWith("255044462d") && b.length > 16;
            case "doc", "xls", "ppt" -> prefix.equals("d0cf11e0a1b11ae1") && b.length >= 512;
            case "docx", "xlsx", "pptx" -> office(b, ext);
            default -> false;
          };
      if (!valid) throw new Problem("格式不支持或文件内容与扩展名不符");
      return new ReportFile(
          phone,
          name,
          ext,
          title,
          HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b)),
          b);
    } catch (IOException | NoSuchAlgorithmException | IllegalArgumentException e) {
      throw new Problem("无法读取文件，请检查格式");
    }
  }

  static boolean office(byte[] bytes, String ext) throws IOException {
    String expected =
        switch (ext) {
          case "docx" -> "word/document.xml";
          case "xlsx" -> "xl/workbook.xml";
          default -> "ppt/presentation.xml";
        };
    try (var zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
      boolean manifest = false, body = false;
      byte[] buf = new byte[8192];
      int entries = 0, size = 0;
      for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
        if (++entries > 2000 || e.getName().toLowerCase(Locale.ROOT).endsWith("vbaproject.bin"))
          return false;
        for (int n; (n = zip.read(buf)) != -1; ) if ((size += n) > 33554432) return false;
        if (e.getSize() > 0) {
          manifest |= e.getName().equals("[Content_Types].xml");
          body |= e.getName().equals(expected);
        }
      }
      return manifest && body;
    }
  }
}
