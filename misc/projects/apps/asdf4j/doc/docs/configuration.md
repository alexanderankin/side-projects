# Configuration

Run `asdf4j info` to see the effective configuration and plugin details
as JSON. Command-line options take precedence over environment variables
and go before the subcommand.

```sh
asdf4j --tool-versions-filename .project-versions current
```

| Option | Environment variable | Default |
| --- | --- | --- |
| `--tool-versions-filename` | `ASDF_TOOL_VERSIONS_FILENAME` | `.tool-versions` |
| `--data-dir` | `ASDF_DATA_DIR` | `~/.asdf` |
| `--config` | `ASDF4J_CONFIG_FILE` | `~/.config/asdf4j.json` |

The version filename applies to every directory in the
[version lookup](versions.md#find-the-active-selection), including your home
directory. The data directory holds plugins, tool versions, downloads and shims.
