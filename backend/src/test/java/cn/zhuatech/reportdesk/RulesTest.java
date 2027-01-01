package cn.zhuatech.reportdesk;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class RulesTest {
  @Test
  void match() {
    assertEquals("19900000032", ReportFile.recipient("样本_19900000032.pdf", ""));
  }

  @Test
  void conflict() {
    assertThrows(Problem.class, () -> ReportFile.recipient("19900000032_19900000033.pdf", ""));
  }

  @Test
  void explicit() {
    assertThrows(Problem.class, () -> ReportFile.recipient("19900000032.pdf", "19900000033"));
  }

  @Test
  void longNumber() {
    assertThrows(Problem.class, () -> ReportFile.recipient("119900000032.pdf", ""));
  }

  @Test
  void wrongFormat() {
    assertThrows(
        Problem.class,
        () ->
            ReportFile.read(
                new MockMultipartFile("files", "a.pdf", "application/pdf", new byte[100]),
                "19900000032"));
  }

  @Test
  void password() {
    assertThrows(Problem.class, () -> Rules.password("短"));
  }

  @Test
  void id() {
    assertThrows(Problem.class, () -> Rules.id(Map.of("id", "-1"), "id"));
  }

  @Test
  void traversal() {
    assertThrows(
        Problem.class,
        () ->
            ReportFile.read(
                new MockMultipartFile("files", "../a.pdf", "application/pdf", new byte[12]),
                "19900000032"));
  }
}
