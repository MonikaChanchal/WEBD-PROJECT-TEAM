package com.example.portfolio.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ReadmeUtilTest {
    @Test
    void stripsBadgesHeadingsAndCode() {
        String md = "# Title\n\n[![Build](https://img.shields.io/x.svg)](https://ci)\n\n"
                + "This tool converts markdown files into tidy HTML pages.\n\n```bash\nmvn install\n```\n";
        String ex = ReadmeUtil.excerpt(md, 200);
        assertEquals("This tool converts markdown files into tidy HTML pages.", ex);
    }

    @Test
    void emptyInputGivesEmptyExcerpt() {
        assertEquals("", ReadmeUtil.excerpt(null, 100));
        assertEquals("", ReadmeUtil.excerpt("   ", 100));
    }
}
