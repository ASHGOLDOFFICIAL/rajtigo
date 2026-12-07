default:
    @just --list

build:
    sbt app/assembly

run:
    sbt app/run

claim-namespace user-id namespace:
    sbt "app/runMain org.aulune.rajtigo.Cli {{user-id}} {{namespace}}"

test:
    sbt test

fmt:
    sbt scalafmtAll

checkstyle:
    sbt scalafmtCheckAll

up:
    podman-compose up -d

down:
    podman-compose down

db-reset:
    podman-compose down -v