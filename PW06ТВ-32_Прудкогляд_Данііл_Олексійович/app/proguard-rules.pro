# Правила R8 для release-збірки (ПЗ 27).
# Модель даних серіалізується вручну через org.json (без рефлексії), тому keep-правил для неї не потрібно.
# Зберігаємо номери рядків для читабельних stack trace у звітах про збої.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
