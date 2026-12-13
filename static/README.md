# Bases de empacotamento

Esta pasta guarda builds nativas usadas como base para empacotar em outro sistema
operacional. Os binários não são versionados; entram no Git apenas este arquivo e
`windows/bases.toml`.

## Windows

O fluxo MSIX reaproveita um app-image gerado pelo `jpackage` no Windows: a pasta
que contém `app/`, `runtime/` e `Minastex Pedidos.exe`.

A base atual está em `static/windows/jdk25-javafx25.0.1/`, extraída do MSI 0.1.3
com `msiextract` e registrada em `windows/bases.toml`. Ela usa Java 25.0.5.1 e
JavaFX 25.0.1.

Para gerar o MSIX da versão atual a partir da raiz do projeto:

```sh
python3 scripts/package.py build msix \
  --app-image static/windows/jdk25-javafx25.0.1 \
  --refresh-app
```

`--refresh-app` recompila os JARs, substitui `app/`, regrava o `.cfg` e mantém
`runtime/` e o executável da base. O comando recusa uma base cujo Java major não
coincida com o JDK local ou cujo runtime não tenha `javafx.controls`.

Quando o JDK ou o JavaFX mudar, crie outra base em `static/windows/`; o runtime
é justamente o que não é reconstruído fora do Windows. Para obter uma base a
partir de outro MSI de release:

```sh
msiextract -C /tmp/minastex-base caminho/do/Minastex.Pedidos-X.Y.Z.msi
mv "/tmp/minastex-base/Minastex Pedidos" static/windows/<base>
```

O primeiro app-image de um aplicativo novo precisa ser gerado no Windows ou no CI;
`--refresh-app` só acelera os releases seguintes.

## Formato de `windows/bases.toml`

Cada seção entre colchetes (`[jdk25-javafx25.0.1]`) é o nome de uma pasta em
`static/windows/`, e as chaves descrevem essa base:

- `java`: versão do runtime Java da base, como aparece em `runtime/release`.
- `javafx`: versão do JavaFX usada na base, igual à `javafx.version` do
  `packaging.toml`.
- `source`: de onde a base veio (URL do MSI de release, máquina Windows ou
  execução do CI), para poder recriá-la depois.

O arquivo é um registro de procedência: o `--refresh-app` valida o Java major e a
presença de `javafx.controls` no runtime, mas ainda não lê nem compara estes
campos. O comando usa o caminho passado em `--app-image`, não a seção do TOML.
