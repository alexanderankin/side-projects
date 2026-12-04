# OpenSSH packaging tests

The logs in `build/` cover OpenSSH 10.6p2 builds and tests in disposable Ubuntu 26.04 Docker containers. The runtime
test launched `sshd` directly on `127.0.0.1:2222`.

| Log under `build/`                               | Result                                                                                                                                                                                                          |
|--------------------------------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `arm64-build.log`, `amd64-build.log`             | Both earlier builds compiled as the host UID and GID and packaged 14 root-owned executables, including `sshd`, `sshd-session`, `sshd-auth`, and `sftp-server`.                                                  |
| `arm64-verify.log`, `amd64-verify.log`           | Both extracted into stock Ubuntu containers. The client and daemon reported 10.6p2, `sshd -t` passed, and `sshd -T` picked up `MaxAuthTries 3` from a test file in `/etc/ssh/sshd_config.d/`.                   |
| `arm64-loopback.log`                             | Public-key login and an SFTP download passed on native ARM64.                                                                                                                                                   |
| `amd64-loopback.log`                             | The daemon listened, but connection setup failed before authentication under amd64 emulation with `prctl(PR_SET_SECCOMP): Invalid argument`. The amd64 results cover the build and config checks.               |
| `quick-build.log`                                | The simplified README build used Docker’s default platform, ARM64 on this machine, and produced `openssh-10.6p2-ubuntu.tar.gz`.                                                                                 |
| `quick-loopback.log`, `quick-loopback-rerun.log` | The first run reached public-key login. SSH consumed the remaining piped script input before the SFTP step could run. The rerun ran the script from a mounted file and passed both login and the SFTP download. |
| `readme-check.xT5AHI/run.log`                    | The restored `wget` and unpack commands worked. The compile stopped when `cp -R` changed the source timestamps and `configure` treated itself as stale.                                                         |
| `readme-check.wEKBlB/run.log`                    | The retry used `cp -a` to preserve timestamps. The download and compile blocks ran together in a fresh directory and produced the tarball.                                                                      |

## What the loopback check did

`build/loopback-check.sh` installed Ubuntu’s OpenSSH packages in the container. It used `dpkg-query -S` to check that
every archived path belonged to one of those packages, then extracted the archive over them. It compared the SSH configs
and host keys before and after extraction, checked every bundled executable with `ldd`, and confirmed that `ssh-keysign`
was installed as `root:root` with mode `4711`.

The script checked the config, created a throwaway user with an Ed25519 key, and used SSH to write a file as that user.
It then downloaded the file via SFTP and checked for the exact line `bundle payload`. The successful SFTP runs show both
the `get` command and that line.
