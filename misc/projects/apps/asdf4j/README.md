# asdf4j

A Java 25 CLI for managing tools through asdf plugins. This version targets Unix
shells. It uses Git for plugin checkouts, executable plugin scripts for installs,
and Bash for plugins that provide `bin/exec-env`.

## Try it in isolation

From this project directory, build the application and add it to your current
shell. The temporary data directory keeps the trial separate from `~/.asdf`.

```sh
../../../../gradlew :misc:projects:apps:asdf4j:installDist
export ASDF_DATA_DIR="$(mktemp -d)"
export PATH="$PWD/build/install/asdf4j/bin:$ASDF_DATA_DIR/shims:$PATH"
mkdir "$ASDF_DATA_DIR/example"
cd "$ASDF_DATA_DIR/example"
```

Choose a plugin you trust. Adding a plugin can immediately run its
`post-plugin-add` hook. For example, given a plugin that provides `demo`:

```sh
asdf4j plugin add demo /path/to/local/git/repository
asdf4j list all demo
asdf4j set demo latest
asdf4j install demo
asdf4j current demo
asdf4j which demo
asdf4j exec demo --version
demo --version
```

Shims call `asdf4j` on PATH. Each invocation selects the tool for the
current directory. `asdf4j shimversions demo` lists all installed providers.
Run `asdf4j reshim demo` after adding executables to an existing installation.

## Version selection

Each tool gets its own lookup. For `my-tool`, `ASDF_MY_TOOL_VERSION` takes
precedence over the nearest matching entry in a `.tool-versions` file.
Search continues up the directory tree, with the home file as a fallback.

```text
demo 2.0 1.9 system  # try these versions in order
other ref:main
local path:/opt/local
```

- `set` writes in the current directory. Use `--parent` for the nearest
  existing file or `--home` for your home file. `latest` and `latest:2.`
  resolve to concrete versions when you run `set`.
- `install` reads all selected versions. `install demo 1.9` installs one
  version without changing the selection. External paths and system tools
  remain unmanaged.
- `plugin update demo [ref]` updates a checkout. `uninstall demo 1.9`
  removes one install. `plugin remove demo` deletes the plugin checkout,
  all its installed versions and its downloads.

## Configuration

Run `asdf4j info` to see the effective config and installed plugin metadata.
Pass global options before the subcommand.

| Option | Environment | Default |
| --- | --- | --- |
| `--data-dir` | `ASDF_DATA_DIR` | `~/.asdf` |
| `--tool-versions-filename` | `ASDF_TOOL_VERSIONS_FILENAME` | `.tool-versions` |
| `--config` | `ASDF4J_CONFIG_FILE` | `~/.config/asdf4j.json` |

The optional JSON file controls download retention and build concurrency.
Omit `concurrency` to use the processor count available to Java.

```json
{
  "alwaysKeepDownload": false,
  "concurrency": 4
}
```
