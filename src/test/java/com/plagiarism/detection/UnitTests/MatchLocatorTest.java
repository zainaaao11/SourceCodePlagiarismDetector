package com.plagiarism.detection.UnitTests;

import com.plagiarism.detection.MatchBlock;
import com.plagiarism.detection.MatchLocator;
import com.plagiarism.domain.AnalysisRun;
import com.plagiarism.domain.AnalysisStatus;
import com.plagiarism.domain.Assignment;
import com.plagiarism.domain.Fingerprint;
import com.plagiarism.domain.Language;
import com.plagiarism.domain.SourceFile;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MatchLocatorTest {
    private final MatchLocator locator = new MatchLocator();
    private final AnalysisRun run = new AnalysisRun(1, new Assignment(1, 1, "Demo", "2026-2027"),
            3, 2, "1.0", LocalDateTime.now(), AnalysisStatus.COMPLETED);

    @Test
    void mapsARenamedJavaPassageBackToTheOriginalUtf16Offsets() {
        SourceFile a = new SourceFile(1, "A.java", "// 📘\r\nint total = 0;\r\n");
        SourceFile b = new SourceFile(2, "B.java", "call();\r\nint result = 42;\r\n");
        List<Fingerprint> saved = List.of(fingerprint(a, 0, 55), fingerprint(b, 4, 55));

        List<MatchBlock> matches = locator.locate(a, Language.JAVA, b, Language.JAVA, run, saved);

        assertEquals(1, matches.size());
        MatchBlock match = matches.get(0);
        assertEquals("int total = 0;", a.content().substring(match.startOffsetA(), match.endOffsetA()));
        assertEquals("int result = 42;", b.content().substring(match.startOffsetB(), match.endOffsetB()));
    }

    @Test
    void rejectsEqualHashesWithDifferentNormalizedTokens() {
        SourceFile a = new SourceFile(1, "A.java", "int total = 0;");
        SourceFile b = new SourceFile(2, "B.java", "return value + 1;");
        List<Fingerprint> saved = List.of(fingerprint(a, 0, 55), fingerprint(b, 0, 55));

        assertTrue(locator.locate(a, Language.JAVA, b, Language.JAVA, run, saved).isEmpty());
    }

    @Test
    void highlightsPythonCodeWhenASharedWindowContainsSyntheticNewlines() {
        SourceFile a = new SourceFile(1, "a.py", "total = 4\nprint(total)\n");
        SourceFile b = new SourceFile(2, "b.py", "result = 5\nprint(result)\n");
        List<Fingerprint> saved = List.of(fingerprint(a, 1, 55), fingerprint(b, 1, 55));

        List<MatchBlock> matches = locator.locate(a, Language.PYTHON, b, Language.PYTHON, run, saved);

        assertEquals(1, matches.size());
        MatchBlock match = matches.get(0);
        assertEquals("total = 4\nprint(total)", a.content().substring(match.startOffsetA(), match.endOffsetA()));
        assertEquals("result = 5\nprint(result)", b.content().substring(match.startOffsetB(), match.endOffsetB()));
    }

    private Fingerprint fingerprint(SourceFile file, int position, long hash) {
        return new Fingerprint(0, file.id(), file.id(), hash, position);
    }
}
