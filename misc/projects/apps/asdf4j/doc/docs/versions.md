# Selecting versions

## Choose a version for a project

Run `asdf4j set python 3.12.4` in the project directory. It writes this
entry to `.tool-versions` and prints the file's path.

```text
python 3.12.4
```

Use `set --parent` to edit the nearest existing version file, starting in
the current directory. Use `set --home` to write to your home directory.

## Find the active selection

asdf4j looks up each tool separately. It starts in the current directory
and walks up the directory tree. The first file that names the tool wins.
Your home directory's version file supplies defaults.

For example, if a subdirectory's file lists only Python, it can still
inherit Node.js from the project root. Run `asdf4j current` in the
subdirectory to see both selections and their sources.

An environment variable takes precedence over the files. In a Unix shell,
you can override the selection for one command without editing the project.

```sh
ASDF_PYTHON_VERSION=3.11.9 asdf4j exec python --version
```

## Try multiple versions in order

```text
python 3.12.4 3.11.9 system
```

asdf4j looks for the requested executable in each version from left to
right. A command such as `python3.11` can come from the second version
even when `python` comes from the first. The final `system` entry searches
`PATH`, skipping the asdf4j shims directory.
