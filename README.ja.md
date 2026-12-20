<p align="center">
  <img src="docs/images/icon.png" width="96" alt="Fumiha アイコン">
</p>

<h1 align="center">Fumiha（フミハ）</h1>

<p align="center">
  <b>電子ペーパー端末、iPhone、iPad で、読む、手で書く、ノートをとる。</b><br>
  静かでオフラインのライブラリ、リーダー、ノート。BOOX Note Air6 C で作られ、Apple のデバイスにも対応しました。
</p>

<p align="center">
  <a href="README.md">English</a> · <a href="README.tr.md">Türkçe</a> · <b>日本語</b>
</p>

<p align="center">
  <img src="docs/images/ja-01.jpg" width="31%" alt="ライブラリ">
  <img src="docs/images/ja-05.jpg" width="31%" alt="縦書き">
  <img src="docs/images/ja-04.jpg" width="31%" alt="ノート">
</p>

多くの読書アプリでは、メモはあとから付け足されたものです。Fumiha はページとペンとノートをひとつの読書として扱います。一節に印をつけ、ノートのページに置き、横に手で書き込み、引用をタップすれば本のそのページへ戻れます。

電子ペーパーのために作りました。影もアニメーションもなく、ページの上に浮かぶものもありません。BOOX 端末では端末のペンエンジンがインクを描くので、書き味がペン先に遅れません。

## できること

- **読む：** PDF、EPUB、CBZ、CBR、TXT、FB2、DRM なしの MOBI。ルビ付きの縦書き、PDF のトリミングと段組み、右綴じのマンガ、EPUB のフォントと余白の調整。
- **手で書く：** 万年筆、ボールペン、鉛筆、木炭、筆、マーカー。3 つのペン、行に沿う図形と線、3 種類の消しゴム、PDF への書き出し。
- **ノート：** 元の本を覚えている引用、多くの用紙と表紙、自分の画像や PDF からの用紙、横向きでは本と並べて表示。
- **スキャンした本：** 見開きにも対応した端末上の文字認識。認識したテキストの検索、引用、読み上げ。
- **聞く：** 画面の最初の行から一文ずつ読み上げ、読んでいる文をページ上で示します。Android では端末上で生成する自然な音声、iPhone と iPad では Premium と Siri の音声。一文表示では、読んでいる文だけが画面の中央に大きく表示され、ひとつ前の文が上に薄く残ります。離れて聞くときや目で追うときに。速度は 0.8× から 2× まで。画面を消しても続き、章の終わりで声を弱めて止まるほか、15・30・60 分で止めることもできます。
- **記録：** 今日・今週・これまでの読書時間、読み終えた本、本ごとの時間。一日の読書目標は Apple Watch でも確認できます。
- **翻訳と辞書：** 選んだ箇所やページ全体をオフラインで翻訳（Android は ML Kit、iOS は Apple Translation）。StarDict、TSV、Android では Yomitan 辞書。
- **デバイス間で：** ライブラリ、読書位置、マーク、ノートを、自分の Google Drive（Android）または iCloud（iPhone、iPad）に同期できます（任意）。Fumiha 自身のサーバーはありません。Wi-Fi のない場所でも QR コードで近くの端末へ、暗号化された直接接続で本を送れます。両方のプラットフォームで開ける 1 ファイルのバックアップ。
- **あなたのもの：** Fumiha のアカウント、広告、トラッキングなし。Calibre（OPDS）カタログ（任意）。日本語、English、Türkçe。iPhone ではロック画面のウィジェットと、ページをめくり読書の記録を表示する Apple Watch アプリ。

<p align="center">
  <img src="docs/images/en-08.jpg" width="31%" alt="一文表示">
  <img src="docs/images/en-10.jpg" width="31%" alt="近くの端末に送る">
  <img src="docs/images/en-09.jpg" width="31%" alt="読書の記録">
</p>

## ホーム画面

アプリを開かずに続きから。カードは BOOX ランチャーと同じサイズで用意しています。最近読んだ本はリスト、大きな表紙、グリッド、本棚、横並びで、最近書いたノートはリストかページで、あるいは両方を並べて表示できます。

<p align="center">
  <img src="docs/images/ja-07.jpg" width="31%" alt="タブレットのホーム画面のウィジェット">
  <img src="docs/images/widget-pair-ja.jpg" width="66%" alt="ライブラリとノートのウィジェット（6×3）">
</p>

## iPhone と iPad

Apple 版は、ライブラリ、リーダーの操作、ノートを Kotlin と Compose Multiplatform で Android と共有し、ページ表示、文字認識、音声、翻訳、Apple Pencil には Apple 自身のフレームワークを使います。各プラットフォームの機能は[機能表](docs/ozellik-tablosu.md)に、iOS 版の構成は [docs/ios.md](docs/ios.md) にあります。

### iPhone

同じライブラリ、リーダー、ノートをスマートフォンでも。一文表示での読み上げや、QR コードで近くの端末へ本を送ることもできます。

<p align="center">
  <img src="docs/images/ios/iphone-01.jpg" width="24%" alt="ライブラリ">
  <img src="docs/images/ios/iphone-02.jpg" width="24%" alt="読書">
  <img src="docs/images/ios/iphone-03.jpg" width="24%" alt="ペンでノート">
</p>

<p align="center">
  <img src="docs/images/ios/iphone-04.jpg" width="24%" alt="一文ずつの読み上げ">
  <img src="docs/images/ios/iphone-05.jpg" width="24%" alt="縦書き">
  <img src="docs/images/ios/iphone-06.jpg" width="24%" alt="近くの端末へ本を送る">
</p>

### iPad

Apple Pencil で書き込み、本とノートを並べて表示できます。

<p align="center">
  <img src="docs/images/ios/ipad-01.jpg" width="31%" alt="ライブラリ">
  <img src="docs/images/ios/ipad-02.jpg" width="31%" alt="余白への書き込み">
  <img src="docs/images/ios/ipad-03.jpg" width="31%" alt="一節に印をつける">
</p>

<p align="center">
  <img src="docs/images/ios/ipad-04.jpg" width="31%" alt="引用と手書き">
  <img src="docs/images/ios/ipad-05.jpg" width="31%" alt="縦書き">
  <img src="docs/images/ios/ipad-06.jpg" width="31%" alt="リーダーのメニュー">
</p>

### Apple Watch

時計から iPhone で開いている本のページをめくり、一日の目標に対する今日の読書、今週の記録、連続日数を確認できます。

<p align="center">
  <img src="docs/images/ios/watch-01.jpg" width="22%" alt="時計からページをめくる">
  <img src="docs/images/ios/watch-02.jpg" width="22%" alt="一日の目標と今日の読書">
  <img src="docs/images/ios/watch-03.jpg" width="22%" alt="読書の記録">
</p>

## インストール

Android 8.0 以降と iOS 17 以降で動作します（翻訳には iOS 18 が必要）。Android では 10 インチの電子ペーパー端末向けに設計しています。Android 版を自分でビルドするには JDK 17 と Android SDK Platform 37 が必要です。

```sh
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

iPhone と iPad 版は Apple Silicon 上の Xcode でビルドします。詳しくは [docs/ios.md](docs/ios.md) を、各バージョンの変更点は [CHANGELOG.md](CHANGELOG.md) をご覧ください。

## プライバシー

本とノートは、同期をオンにしない限り端末に残ります。オンにした場合も、送られるのは自分の Drive か iCloud だけです。Android では、端末上で文字を認識・翻訳する Google ML Kit が独自の診断データを Google に送信します。本の文章は送信されません。全文：[English](docs/privacy.en.md) · [Türkçe](docs/privacy.md)

## 名前

*文*（ふみ）は書かれたもの、手紙。*羽*（は）は翼、羽根。読む言葉と、それに応える羽根ペン。

## ライセンス

Fumiha は [GNU General Public License v3.0](LICENSE) のフリーソフトウェアです。使用しているライブラリとそのライセンスは、アプリの **設定 → このアプリについて** に記載しています。
