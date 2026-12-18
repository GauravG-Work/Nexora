# Local resource budget

The project must stay below 4 GB of RAM. Use a conservative 4,000,000,000-byte ceiling. Limit Nexora containers to a combined 2,560 MiB and host development processes to 768 MiB. The remaining headroom covers transient overhead. Run memory-intensive builds and tests sequentially.

Every Nexora container must carry the `com.nexora.project=true` label and have a hard memory limit with swap capped to the same amount. Database integration tests use 512 MiB for PostgreSQL and 384 MiB for Flyway. Future Compose services must declare limits and fit the aggregate budget.

The GTX 1050 has 3 GiB of VRAM on this machine. Core services use CPU execution. Use the GPU only for small optional tasks after verifying driver and framework compatibility and available VRAM. Avoid running local language models alongside the stack. GPU memory is separate from the host RAM budget.

Docker Desktop and other applications consume additional system memory. Docker's container limits do not cap the shared Docker Desktop virtual machine or unrelated processes. Monitor the host when running the stack.
