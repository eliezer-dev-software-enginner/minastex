# PDF orientado a dados

O pedido comercial usa o motor reutilizável `pack.utilities.pdf.DataPdf`, mantido
em `pack-utilities`. Essa é a consolidação como biblioteca do gerador orientado a
dados iniciado no Plics SW. O Gobitech Pesagem ainda possui exportadores específicos
e pode ser migrado posteriormente, sem vincular a biblioteca ao domínio de pesagem.

## Responsabilidades

- `src/main/resources/pdf/order.jsonc` define página, fontes, cabeçalho, logomarca,
  linhas espessas com textos de seção, tabela, cores e espaçamentos.
- `src/main/resources/pdf/order-sections.jsonc` reúne os blocos opcionais estáticos.
- `src/main/resources/assets/minastex-logo-pdf.png` é a variante recortada da
  identidade oficial usada no cabeçalho, sem as margens brancas do arquivo original.
- `OrderPdf` transforma `Store.Order` e `Store.Company` em mapas com valores já
  calculados e formatados e compõe um template com as seções aplicáveis ao pedido.
  Ele não conhece PDFBox nem coordenadas de desenho.
- `DataPdf` interpreta o JSONC, resolve expressões `${campo}`, compõe texto e
  linhas, estiliza e pagina tabelas, repete o cabeçalho e grava o documento.
- `AppController` usa o mesmo caminho para prévia e exportação.

Os dois arquivos JSONC são a fonte de verdade do layout. Mudanças de apresentação devem
ser feitas neles; cálculos comerciais e formatações do domínio permanecem no aplicativo. A API do
motor não recebe classes Minastex, o que permite reutilizá-la em outros projetos.

## Identidade do pedido

O layout segue a referência comercial real fornecida pela Minastex: `PEDIDO` e
número ficam à esquerda, centralizados aproximadamente na altura da logomarca; os dados cadastrais são alinhados à base dessa
coluna. Na direita ficam a logomarca e a data, empilhadas nessa ordem. Esse arranjo
equilibra o cabeçalho e evita uma área vazia sob os dados cadastrais; abaixo ficam blocos azuis para cliente, itens e condições
comerciais, detalhes verdes e total destacado. Os itens de grupos de
acabamento são achatados em uma única tabela com descrição, dimensões lineares em
metros, quantidade, metragem total em metros quadrados, preço por metro quadrado e
total. A coluna `PREÇO/M²` preserva o preço comercial cadastrado no grupo; ela não
é o valor calculado de uma peça. A metragem de cada linha é
`comprimento × largura × quantidade`. O cabeçalho
também apresenta razão social/CNPJ, endereço, telefone e e-mail cadastrados para a
Minastex; valores ausentes são omitidos.

A descrição dos itens usa `wrap: true` no template. O motor aumenta a altura da
linha conforme o texto e mantém a paginação da tabela, inclusive quando um item
passa para a página seguinte.

O resumo financeiro alinha subtotal, IPI e total à direita. O total usa um `TEXT`
alinhado à direita sobre uma `LINE` espessa. O motor quebra o texto caso
um valor excepcionalmente longo exceda a largura disponível.

Nome, CPF/CNPJ, telefone, e-mail e endereço do cliente são copiados para o pedido
quando ele é salvo. Esse snapshot evita que uma edição futura do cadastro altere um documento
comercial histórico. Pedidos antigos continuam compatíveis e simplesmente omitem
os campos de contato que ainda não existiam.

Documento, telefone, e-mail, endereço, observações, forma de pagamento, frete e
prazo são blocos opcionais: o PDF não renderiza o respectivo rótulo nem reserva
sua área quando o valor está vazio.
O mapeamento de dados calcula `podeExibirPagamento`, `podeExibirFrete`,
`podeExibirPrazo` e `podeExibirPix`. `OrderPdf` seleciona separadamente cada bloco
estático, preservando todas as combinações de campos opcionais. Por exemplo,
o bloco PIX exige dados bancários habilitados e preenchidos, além de uma chave
PIX não vazia. O template entregue ao `DataPdf` não contém elementos `IF`.

O template de produção composto a partir de `order.jsonc` e `order-sections.jsonc` usa fluxo,
`pageHeader` e tabela paginada. O exemplo absoluto editável no Amigo PDF
representa uma página de referência, mas não substitui a paginação do pedido
de produção. Uma conversão precisa preservar o cabeçalho repetido e as linhas
que continuam em páginas seguintes.
O `order.jsonc` de produção ainda não pode ser aberto no canvas editável do
Amigo PDF. O editor recusa esse arquivo sem substituir o documento visual aberto.
`docs/examples/order-preview-data.json` contém dados ilustrativos para avaliar
o template composto com o motor DataPdf; não é usado no pedido de produção.
Os títulos de seção são compostos por `LINE` e `TEXT` com
`spacingBefore` e `padding` horizontal.

## Validação

`OrderTest` gera um pedido comercial de uma página para revisão visual e outro de
várias páginas. A regressão do total reproduz os dados do pedido Beatriz fornecido
em 24/11/2026: cinco medidas, quantidades, preço de R$ 13,85/m², subtotal de
R$ 167.798,85, IPI de R$ 5.453,46 e total de R$ 173.252,31. O teste também verifica
cabeçalho repetido, data extensa em português, contatos formatados, ausência integral dos blocos opcionais
vazios, um cenário com exatamente 20 itens, seções comerciais, paginação e dados
bancários opcionais. Os artefatos
de diagnóstico ficam em `build/reports/pdf-preview/` e não são versionados.

`DataPdfTest`, em `pack-utilities`, testa o motor isoladamente com JSONC, repetição,
rejeição de `IF`, linhas coloridas, tabela estilizada e paginação. Ao alterar o
motor, execute e publique a biblioteca antes de validar o aplicativo:

```sh
cd applications/pack-utilities
./gradlew test publishToMavenLocal

cd ../minastex-pedidos
./gradlew test -PuseLocalSources=false --rerun-tasks
```

O teste `OrderTest.generatesTenItemSampleOrder` gera um pedido fictício completo
com 10 itens em `build/reports/pdf-preview/pedido-exemplo-10-itens.pdf` para
revisão do layout e da quebra de descrições longas.
