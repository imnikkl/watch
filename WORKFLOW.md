# Workflow — două mașini în paralel (PC + Mac)

Două sesiuni Claude Code lucrează în paralel: una pe PC (branch `lucru-pc`),
una pe Mac (branch `lucru-mac`). Git îmbină munca fără să pierzi cod.

Repo: https://github.com/imnikkl/watch

---

## Setup pe Mac (o singură dată)

```bash
git clone https://github.com/imnikkl/watch.git
cd watch
git config --global user.name "nikki"
git config --global user.email "niki4iyt@gmail.com"
git checkout -b lucru-mac
git push -u origin lucru-mac
```

Pe PC ești deja pe branch-ul `lucru-pc`.

---

## Rutina zilnică (pe AMBELE mașini, în folderul `watch`)

### 1. Înainte să începi (iei ce a făcut cealaltă mașină)
```bash
git pull origin main
```

### 2. Lucrezi normal — dai prompturi la Claude Code

### 3. Salvezi / trimiți munca (de câte ori vrei)
```bash
git add -A
git commit -m "ce a făcut Claude"
git push
```

---

## Unirea muncii din ambele părți (de pe oricare mașină)

```bash
git checkout main
git pull
git merge lucru-pc
git merge lucru-mac
git push
```

Git combină tot automat. Dacă ambele au modificat exact aceleași linii,
îți arată conflictul; alegi versiunea bună în fișier, apoi:

```bash
git add -A
git commit -m "merge"
git push
```

După merge, readu munca în branch-urile de lucru ca să rămână sincronizate:
```bash
git checkout lucru-pc   # (sau lucru-mac pe cealaltă mașină)
git merge main
git push
```

---

## Reguli de aur

- **NU** folosi Dropbox/iCloud pe folderul `watch` — Git e suficient și sigur.
- Fă `commit` + `push` des — e plasa ta de siguranță.
- `git pull origin main` înainte de fiecare sesiune nouă de lucru.
- Niciodată nu te sperii de un „conflict”: Git nu pierde nimic, doar te întreabă.
