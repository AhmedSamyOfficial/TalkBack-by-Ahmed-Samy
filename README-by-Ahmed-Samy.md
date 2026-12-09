# TalkBack-by-Ahmed-Samy

فرع معدّل من **TalkBack** — قارئ الشاشة مفتوح المصدر لأندرويد من جوجل.

- المشروع الأصلي: https://github.com/google/talkback
- الفرع الأساسي هنا: `snapshot-2026.03`، مبني على **آخر snapshot متاح** في المستودع الأصلي: كوميت `229212fd` بتاريخ **2026-03-19**.
- **ملاحظة عن الإصدارات:** آخر tag في المستودع الأصلي هو `6.1.1` من سنة **2018**، ومفيش أي tag بعده. الشجرة العامة بتتحدّث على فترات (فبراير ٢٠٢٤، أكتوبر ٢٠٢٤، مارس ٢٠٢٦) بس من غير وسوم، والـ`targetSdkVersion` فيها **30**.

## الرخصة

المشروع الأصلي مرخّص بـ **Apache License 2.0**. أي تعديل هنا يفضل تحت نفس الرخصة، وملفات LICENSE / NOTICE الأصلية تفضل زي ما هي.

## سحب تحديثات الأصل

```
git remote add upstream https://github.com/google/talkback.git
git fetch upstream
git merge upstream/master
```
