# Pruebas de `database.rules.json`

```
cd firebase/tests && npm install
npm run test:emulator   # emulador oficial (requiere firebase-tools y Java): firebase emulators:exec
npm run test:local      # evaluador local (targaryen), sin emulador
```

Despliegue de reglas (desde `firebase/`): `firebase deploy --only database --project <project-id>`.

Notas de diseño:
- Las reglas de RTDB no pueden contar hijos (no existe `numChildren()`), así que el tope de 8 miembros
  se aplica con 8 slots exclusivos (`rooms/{code}/slots/0..7`). Ver comentarios en las reglas.
- Avatar: tope 30 000 caracteres (peor caso medido: ~25 000 con ruido puro a 160 px, calidad 82).
