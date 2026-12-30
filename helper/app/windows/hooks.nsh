; The program undoes what it did: the launcher profile, its folder and the keys. Worlds are kept next to it.
; A running game holds its files. "Abort" keeps the program, so that it can finish the work later. "Ignore", and
; an uninstaller without a window (/S), go on and leave what could not be removed.
!macro NSIS_HOOK_PREUNINSTALL
  ${If} $UpdateMode <> 1
    Push $0
    borya_remove:
    ExecWait '"$INSTDIR\${MAINBINARYNAME}.exe" --remove' $0
    ${If} $0 <> 0
      MessageBox MB_ABORTRETRYIGNORE|MB_ICONEXCLAMATION "Закройте Minecraft и повторите. / Close Minecraft and try again. / Cierra Minecraft y prueba otra vez." /SD IDIGNORE IDRETRY borya_remove IDIGNORE borya_go_on
      Pop $0
      Abort
      borya_go_on:
    ${EndIf}
    Pop $0
  ${EndIf}
!macroend
