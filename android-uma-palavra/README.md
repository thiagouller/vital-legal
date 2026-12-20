# Uma Palavra

Teclado de Android que ensina inglês enquanto você conversa em português.

Você escreve a mensagem que ia escrever de qualquer jeito. A barra de
sugestões mostra a frase em inglês e acende **uma palavra só** — com o
português dela no balão ao lado e um coração para guardá-la.

A ideia é não ter momento de estudo. Uma palavra por mensagem, várias vezes
ao dia, é o volume que gruda.

## Por que tradução no próprio aparelho

O ML Kit baixa um modelo de uns 30 MB na primeira vez e depois disso nada
sai do telefone. Isso não é detalhe de implementação, é o produto:

- **Privacidade.** Um teclado enxerga senha, cartão, conversa com médico.
  Mandar isso para um servidor seria indefensável.
- **Custo.** Zero por usuário, para sempre. Um LLM por tecla digitada não
  fecha a conta de jeito nenhum.
- **Velocidade.** Milissegundos, sem rede, funciona no avião e no metrô.

Mesmo assim, `Privacy.kt` recusa traduzir campo de senha, e-mail, telefone,
endereço e qualquer campo marcado com `IME_FLAG_NO_PERSONALIZED_LEARNING`.

## Qual palavra acende

A parte menos óbvia. A primeira versão escolhia a palavra mais longa da
frase, e em *"Perfeito, até amanhã"* ela acendia **"Perfeito"** — um cognato
que não ensina nada a quem fala português.

Então a escolha acontece **depois** de traduzir, e a régua é a distância
entre as duas grafias:

| frase | por tamanho | pela régua atual |
|---|---|---|
| Perfeito, até amanhã | Perfeito (perfect) | **amanhã** (tomorrow) |
| Quanto ficou a entrega? | ficou (was) | **entrega** (delivery) |
| Vou enviar o contrato assinado | contrato (contract) | **enviar** (send) |

Duas travas sustentam isso, em `WordPicker.kt`:

- **Cognato não vale ficha.** `contrato` → `contract` a pessoa já acerta
  sozinha. Quanto mais parecidas as grafias, menor a nota.
- **Palavra funcional do inglês não vale ficha.** Sem isso `ficou` vira
  `was`, e ninguém precisa aprender `was` numa barra de teclado.

Nada disso usa modelo de IA. É lista de parada, distância de Levenshtein e
um peso por tamanho.

## Como compilar

Precisa do Android SDK (plataforma 35) e de um JDK 17 ou mais novo.

```bash
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Depois, no aparelho:

1. Abra o app **Uma Palavra** e toque em *Baixar modelo* (uma vez só, precisa
   de rede).
2. *Abrir os ajustes de teclado* e ative "Uma Palavra — teclado".
3. *Trocar de teclado* e escolha ele.

## Mapa do código

| arquivo | o que faz |
|---|---|
| `UmaPalavraIME.kt` | o serviço do teclado; lê a frase, traduz, escolhe a palavra |
| `KeyboardView.kt` | as teclas, as três camadas (letras, acentos, símbolos) |
| `SuggestionStrip.kt` | a barra laranja: frase, balão, coração, botão de ligar/desligar |
| `WordPicker.kt` | qual palavra ensinar, e a régua de cognato |
| `Translation.kt` | ML Kit, download do modelo e cache |
| `Privacy.kt` | onde o teclado se recusa a olhar |
| `Vocabulary.kt` | as palavras guardadas |
| `MainActivity.kt` | ativar o teclado, baixar o modelo, ver a lista |

## Estado

O projeto está completo e comentado, mas **ainda não foi compilado nenhuma
vez** — foi escrito num ambiente sem o Android SDK. Espere acertos de
compilação na primeira build.

Ainda não existe: iOS (lá o teclado não tem rede sem "Acesso Total", então o
caminho é o framework Translation da Apple), revisão espaçada das palavras
guardadas, e sugestão de palavra do próprio teclado (o que uma barra de
sugestões normalmente faz).
