; The program undoes what it did: the launcher profile, its folder and the keys. Worlds are kept next to it.
; A running game holds its files. Without a window (/S) the uninstaller goes on and leaves what it could not remove.
!macro NSIS_HOOK_PREUNINSTALL
  ${If} $UpdateMode <> 1
    Push $0
    borya_remove:
    ExecWait '"$INSTDIR\${MAINBINARYNAME}.exe" --remove' $0
    ${If} $0 <> 0
      MessageBox MB_RETRYCANCEL|MB_ICONEXCLAMATION "Закройте Minecraft и повторите. / Close Minecraft and try again. / Cierra Minecraft y prueba otra vez." /SD IDCANCEL IDRETRY borya_remove
    ${EndIf}
    Pop $0
  ${EndIf}
!macroend
