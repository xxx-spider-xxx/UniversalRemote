<#
  Restores UniversalRemote to the pre-change snapshot taken 2026-12-31.

  Usage:
    powershell -ExecutionPolicy Bypass -File .\revert_to_backup.ps1

  Overwrites the working tree with the backup, then you rebuild in Android Studio.
#>

$Backup = 'C:\Users\xxxsp\AndroidStudioProjects\_backup_UniversalRemote_20261231'
$Target = 'C:\Users\xxxsp\AndroidStudioProjects\UniversalRemote'

if (-not (Test-Path -LiteralPath $Backup)) {
    Write-Error "Backup not found at $Backup"
    exit 1
}

Write-Host "Restoring $Target from $Backup ..."
Copy-Item -Path (Join-Path $Backup '*') -Destination $Target -Recurse -Force

# Drop stale build output so Gradle cannot reuse classes from the changed tree.
$BuildDir = Join-Path $Target 'app\build'
if (Test-Path -LiteralPath $BuildDir) {
    Remove-Item -LiteralPath $BuildDir -Recurse -Force
    Write-Host "Cleared app\build."
}

Write-Host "Done. Reopen Android Studio and run Sync Project with Gradle Files."