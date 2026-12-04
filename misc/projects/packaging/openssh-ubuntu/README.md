# openssh packaging

background: replacing openssh built from source on ubuntu not trivial

https://cloudflare.cdn.openbsd.org/pub/OpenBSD/OpenSSH/portable/

latest at time of writing:

```
openssh-10.6p2
```

```shell
mkdir -p build && cd build && wget -N https://cloudflare.cdn.openbsd.org/pub/OpenBSD/OpenSSH/portable/openssh-10.6p2.tar.gz && tar xaf openssh-10.6p2.tar.gz 
```

compile:

```shell
docker run --rm --name openssh-packaging -v $PWD:/w:ro -w /w -v $PWD/build:/build:rw -u "$(id -u):$(id -g)" ubuntu:26.04 bash -c '
  apt-get update
  apt-get install -y ...
  ./configure
  make
  make install
  cp -r /etc/ssh /usr/... /build/openssh-artifacts/
'
```

bundle into tar file you can extract on your server (`tar -C / --strip...`)

```shell

```

and extract on server with this command:

```shell

```
