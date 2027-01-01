# বাড়ির হিসাব খাতা
ভাড়া, খরচ আর সাবমিটারের হিসাবের ওয়েব অ্যাপ। ডাটা থাকে মালিকের নিজের Firebase (Firestore)-এ, এই রিপোতে কোনো হিসাব থাকে না।

- `config.js`: Firebase web config (গোপন কিছু না, সুরক্ষা দেয় `firestore.rules`)
- `firestore.rules`: Firebase Console > Firestore > Rules-এ বসাতে হবে, `OWNER_EMAIL` বদলে
- `fb.js`: Firebase SDK, একসাথে করা
- `android/`: Android অ্যাপ (ওয়েবসাইটটাই ভেতরে চলে, সাথে নিজে নিজে SMS)। বানাতে `android/build.sh`; সাইন করার চাবি এই রিপোতে নেই
- `barir-hisab.apk`: বানানো অ্যাপ
