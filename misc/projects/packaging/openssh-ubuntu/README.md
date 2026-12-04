# openssh packaging

background: replacing openssh built from source on ubuntu not trivial

https://cloudflare.cdn.openbsd.org/pub/OpenBSD/OpenSSH/portable/

latest at time of writing:

```
openssh-10.6p2
```

```shell
mkdir -p build && (cd build && wget -N https://cloudflare.cdn.openbsd.org/pub/OpenBSD/OpenSSH/portable/openssh-10.6p2.tar.gz && tar xaf openssh-10.6p2.tar.gz)
```

compile:

```shell
echo -e 'FROM ubuntu:26.04\nRUN apt-get update && DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends build-essential pkg-config libssl-dev zlib1g-dev libpam0g-dev libedit-dev libkrb5-dev libselinux1-dev libaudit-dev libfido2-dev' \
  | docker build -t openssh-build - \
  ;
```

```shell
docker run --rm -u "$(id -u):$(id -g)" -e HOME=/tmp -v "$PWD/build:/build" -w /tmp \
  openssh-build bash -euo pipefail -c '
    cp -a /build/openssh-10.6p2 .
    cd openssh-10.6p2
    ./configure \
      --prefix=/usr \
      --sysconfdir=/etc/ssh \
      --libexecdir=/usr/lib/openssh \
      --with-privsep-path=/run/sshd \
      --with-pid-dir=/run \
      --with-pam \
      --with-libedit \
      --with-kerberos5=/usr \
      --with-selinux \
      --with-audit=linux \
      --with-security-key-builtin \
      --with-xauth=/usr/bin/xauth
    make -j "$(nproc)"
    make DESTDIR=/tmp/stage install-nosysconf
    cd /tmp/stage
    find usr/bin usr/sbin usr/lib/openssh -type f |
      tar --owner=0 --group=0 -czf /build/openssh-10.6p2-ubuntu.tar.gz.tmp -T -
    mv /build/openssh-10.6p2-ubuntu.tar.gz.tmp /build/openssh-10.6p2-ubuntu.tar.gz
  '
```

`--sysconfdir=/etc/ssh` lets Ubuntu's `sshd_config` load `sshd_config.d/*.conf`.

## Install

and extract on server with this command:

```shell
(
sudo tar --numeric-owner -xzpf build/openssh-10.6p2-ubuntu.tar.gz -C / \
  || { echo 'failure on extraction'; exit 1; }
sudo install -d -m 0755 /run/sshd && sudo /usr/sbin/sshd -t \
  || { echo 'failure on sshd config check'; exit 1; }
)
```

If you use `ssh.socket`, translate any custom `ListenStream` entries into `Port` or `ListenAddress` in `sshd_config`.
Set aside any service drop-in that requires the socket, then switch to `ssh.service`.

```shell
(
sudo systemctl disable --now ssh.socket && sudo systemctl daemon-reload && sudo systemctl enable ssh.service \
  || { echo 'failure on switching to ssh.service'; exit 1; }
sudo systemctl restart ssh.service || { echo 'failure on ssh.service restart'; exit 1; }
)
```

Try a new login before closing the console. See [UNINSTALL.md](UNINSTALL.md) to roll back.
