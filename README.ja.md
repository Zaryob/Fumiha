<p align="center">
  <img src="docs/images/icon.png" width="96" alt="Fumiha アイコン">
</p>

<h1 align="center">Fumiha（フミハ）</h1>

<p align="center">
  <b>電子ペーパー端末で、読む、手で書く、ノートをとる。</b><br>
  BOOX Note Air6 C で作られた、静かでオフラインのライブラリ、リーダー、ノート。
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
- **オフラインで、あなたのもの：** アカウント、広告、アクセス解析なし（[プライバシーポリシー](PRIVACY.md)）。オフライン辞書、読み上げ、Calibre カタログ（任意）、バックアップ。

## ホーム画面

アプリを開かずに続きから。カードは BOOX ランチャーと同じサイズで用意しています。最近読んだ本はリスト、大きな表紙、グリッド、本棚、横並びで、最近書いたノートはリストかページで、あるいは両方を並べて表示できます。

<p align="center">
  <img src="docs/images/widget-pair-ja.jpg" width="62%" alt="ライブラリとノートのウィジェット（6×3）">
  <img src="docs/images/widget-row-ja.jpg" width="35%" alt="ライブラリ横並びのウィジェット（4×3）">
</p>

## インストール

Android 8.0 以降で動作し、10 インチの電子ペーパー端末向けに設計しています。自分でビルドするには JDK 17 と Android SDK Platform 36 が必要です。

```sh
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## 名前

*文*（ふみ）は書かれたもの、手紙。*羽*（は）は翼、羽根。読む言葉と、それに応える羽根ペン。

## ライセンス

Fumiha は [GNU General Public License v3.0](LICENSE) のフリーソフトウェアです。使用しているライブラリとそのライセンスは、アプリの **設定 → このアプリについて** に記載しています。
