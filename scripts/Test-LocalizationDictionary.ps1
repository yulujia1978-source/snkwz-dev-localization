[CmdletBinding()]
param(
    [string]$DictionaryDirectory = (Join-Path (Split-Path -Parent $PSScriptRoot) 'dictionary')
)

$ErrorActionPreference = 'Stop'
$encoding = [System.Text.UTF8Encoding]::new($false, $true)
$header = "Project" + [char]9 + ('Id','Source','Target','Evidence','Reference' -join [char]9)
$files = @(Get-ChildItem -LiteralPath $DictionaryDirectory -Filter '*.tsv' -File)
if ($files.Count -eq 0) { throw "No TSV dictionaries found: $DictionaryDirectory" }

$keys = [System.Collections.Generic.HashSet[string]]::new([System.StringComparer]::Ordinal)
foreach ($file in $files) {
    $body = $encoding.GetString([System.IO.File]::ReadAllBytes($file.FullName))
    $lines = ($body.TrimStart([char]0xFEFF) -replace '\r?\n\z', '') -split '\r?\n'
    if ($lines.Count -lt 2 -or $lines[0] -cne $header) {
        throw "Missing rows or invalid TSV header: $($file.FullName)"
    }

    for ($index = 1; $index -lt $lines.Count; $index++) {
        $columns = $lines[$index].Split([char]9)
        $location = "$($file.FullName):$($index + 1)"
        if ($columns.Count -ne 6 -or ($columns | Where-Object { [string]::IsNullOrWhiteSpace($_) })) {
            throw "Expected six non-empty fields at $location"
        }
        if ($columns[4] -cnotin @('source','static-roundtrip','draft')) {
            throw "Invalid evidence status at $location"
        }
        if (-not $keys.Add($columns[0] + [char]9 + $columns[1])) {
            throw "Duplicate project and ID at $location"
        }
    }
    [pscustomobject]@{ Dictionary = $file.Name; Entries = $lines.Count - 1 }
}
