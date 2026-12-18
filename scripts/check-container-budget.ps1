$ErrorActionPreference = 'Stop'
$ids = @(docker ps -q --filter 'label=com.nexora.project=true')
if ($LASTEXITCODE -ne 0) { throw 'Docker is unavailable' }
$total = 0L
foreach ($id in $ids) {
    $limit = [long](docker inspect --format '{{.HostConfig.Memory}}' $id)
    $swap = [long](docker inspect --format '{{.HostConfig.MemorySwap}}' $id)
    if ($limit -le 0 -or $swap -ne $limit) { throw "Container $id lacks a hard RAM and swap limit" }
    $total += $limit
}
if ($total -gt 2048MB) { throw "Nexora container limits exceed 2048 MiB" }
Write-Output ("Nexora container limits {0:N0} / 2048 MiB" -f ($total / 1MB))
if ($ids.Count -gt 0) { docker stats --no-stream --format '{{.Name}} {{.MemUsage}}' $ids }
