# asdf4j

asdf4j is a Java prototype that reads `.tool-versions` files and uses asdf
plugins to run the tools a project selects.

## Which Python will run here?

From a project directory, try these commands in order.

```sh
asdf4j current python
asdf4j which python
asdf4j exec python --version
```

`current` shows the selected versions and where they came from. `which`
prints the executable path. `exec` runs that executable with the arguments
you supply.

See [Selecting versions](versions.md) to change the choice for a project
or [Configuration](configuration.md) to change where asdf4j looks for files.

For background on the plugin ecosystem, see the
[official asdf documentation](https://asdf-vm.com/guide/introduction.html).
