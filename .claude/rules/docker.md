---
paths:
  - "**/Dockerfile*"
  - "docker/**"
---

# Docker

- Don't run `apt-get update` or scripts downloaded from elsewhere. System packages belong in the base image, `agr_base_linux_env`, which is built in another repository.
- Don't change the base image or JVM memory settings unless the user asks. Where a heap size is set, keep the initial and maximum size the same.
- Build steps must not change files that are tracked in git, such as `pom.xml`, in the checkout.
- `Dockerfile` builds every module and runs the unit tests, so a failing test stops the deployment. The `Dockerfile.agr_*` files each build one module.
