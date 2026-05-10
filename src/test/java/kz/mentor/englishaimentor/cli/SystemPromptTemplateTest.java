package kz.mentor.englishaimentor.cli;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SystemPromptTemplateTest {

    @Test
    void shouldGeneratePromptWithStyle() {
        String result = SystemPromptTemplate.generate("Grammar", "strict");

        assertThat(result)
                .startsWith("Ты — опытный и доброжелательный преподаватель английского языка.")
                .contains("на русском языке")
                .contains("вежливым, терпеливым и поддерживающим")
                .endsWith("Тема занятия: Grammar.\nСтиль преподавания: strict.");
    }

    @Test
    void shouldGeneratePromptWithoutStyle() {
        String result = SystemPromptTemplate.generate("Grammar", null);
        assertThat(result)
                .contains("на русском языке")
                .endsWith("Тема занятия: Grammar.")
                .doesNotContain("Стиль преподавания");

        result = SystemPromptTemplate.generate("Grammar", "   ");
        assertThat(result)
                .endsWith("Тема занятия: Grammar.")
                .doesNotContain("Стиль преподавания");
    }
}
