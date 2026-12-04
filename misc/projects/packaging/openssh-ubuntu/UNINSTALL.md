# Restore Ubuntu's OpenSSH packages

Keep your current SSH session open and use the server console if available. Reinstall the Ubuntu packages to replace the binaries from the tarball. [Ubuntu apt-get manual](https://manpages.ubuntu.com/manpages/resolute/man8/apt-get.8.html)

```shell
sudo apt-get update
sudo apt-get install --reinstall openssh-client openssh-server openssh-sftp-server
sudo install -d -m 0755 /run/sshd
sudo /usr/sbin/sshd -t
/usr/sbin/sshd -V
```

Continue once the reinstall and configuration check succeed.

## If the server originally used `ssh.socket`

If you switched to `ssh.service` for the tarball, restore any socket-related drop-ins you moved aside, then re-enable socket activation. [Ubuntu socket restoration example](https://lists.ubuntu.com/archives/foundations-bugs/2024-November/527733.html)

```shell
sudo systemctl daemon-reload
sudo systemctl disable --now ssh.service
sudo systemctl enable --now ssh.socket
sudo systemctl status ssh.socket
```

If you kept socket activation throughout, run `sudo systemctl try-restart ssh.service` to restart the daemon if it is already running. Otherwise, the socket starts it on the next connection.

## If the server originally used `ssh.service`

```shell
sudo systemctl restart ssh.service
sudo systemctl status ssh.service
```

Verify a fresh SSH login before closing your current session.
