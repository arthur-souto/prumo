package io.github.arthursouto.prumo.domain.model.story;

/**
 * Who made a status or column change: a person on the board, the GitHub pull request sync, or an AI agent working
 * through the MCP server on behalf of the owner of its token.
 */
public enum ChangeSource {
    USER,
    GITHUB,
    AGENT
}
