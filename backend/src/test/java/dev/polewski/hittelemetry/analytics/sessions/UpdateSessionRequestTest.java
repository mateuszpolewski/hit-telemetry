package dev.polewski.hittelemetry.analytics.sessions;

import static org.assertj.core.api.Assertions.assertThat;

import dev.polewski.hittelemetry.analytics.sessions.SessionMessages.UpdateSessionRequest;
import org.junit.jupiter.api.Test;

class UpdateSessionRequestTest {

    @Test
    void stripsSurroundingWhitespace() {
        assertThat(new UpdateSessionRequest("  felt strong\n").normalizedNotes()).isEqualTo("felt strong");
    }

    @Test
    void treatsBlankAndMissingNotesAsCleared() {
        assertThat(new UpdateSessionRequest(" \n\t").normalizedNotes()).isNull();
        assertThat(new UpdateSessionRequest(null).normalizedNotes()).isNull();
    }

    @Test
    void keepsInnerLineBreaks() {
        assertThat(new UpdateSessionRequest("line one\nline two").normalizedNotes()).isEqualTo("line one\nline two");
    }
}
