; The program undoes what it did: the launcher profile, its folder and the keys. Worlds are kept next to it.
!macro NSIS_HOOK_PREUNINSTALL
  ${If} $UpdateMode <> 1
    ExecWait '"$INSTDIR\${MAINBINARYNAME}.exe" --remove'
  ${EndIf}
!macroend
