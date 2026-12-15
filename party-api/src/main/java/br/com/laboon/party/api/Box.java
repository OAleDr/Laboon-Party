package br.com.laboon.party.api;

import org.bukkit.Location;
import org.bukkit.World;

import java.util.Random;

/**
 * Caixa de blocos de uma arena (cantos inclusivos, em coordenadas de bloco): a área de chegada de uma corrida, o chão
 * do TNT Run, os limites da arena... {@code contains} vale para qualquer ponto dentro dos blocos da caixa.
 */
public record Box(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {

    public Box {
        if (minX > maxX) { int t = minX; minX = maxX; maxX = t; }
        if (minY > maxY) { int t = minY; minY = maxY; maxY = t; }
        if (minZ > maxZ) { int t = minZ; minZ = maxZ; maxZ = t; }
    }

    public static Box of(int x1, int y1, int z1, int x2, int y2, int z2) {
        return new Box(x1, y1, z1, x2, y2, z2);
    }

    public boolean contains(double x, double y, double z) {
        return x >= minX && x < maxX + 1 && y >= minY && y < maxY + 1 && z >= minZ && z < maxZ + 1;
    }

    public boolean contains(Location at) {
        return at != null && contains(at.getX(), at.getY(), at.getZ());
    }

    public boolean containsBlock(int x, int y, int z) {
        return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
    }

    /** Só no plano X/Z (ignora a altura): "está em cima do chão da arena". */
    public boolean containsColumn(double x, double z) {
        return x >= minX && x < maxX + 1 && z >= minZ && z < maxZ + 1;
    }

    public int sizeX() { return maxX - minX + 1; }
    public int sizeY() { return maxY - minY + 1; }
    public int sizeZ() { return maxZ - minZ + 1; }

    public long volume() {
        return (long) sizeX() * sizeY() * sizeZ();
    }

    public Location center(World world) {
        return new Location(world, (minX + maxX + 1) / 2.0, minY, (minZ + maxZ + 1) / 2.0);
    }

    /** Ponto aleatório no topo da caixa (centro de um bloco), para soltar itens ou alvos. */
    public Location randomTop(World world, Random random) {
        return new Location(world, minX + random.nextInt(sizeX()) + 0.5, maxY + 1, minZ + random.nextInt(sizeZ()) + 0.5);
    }

    public Box expand(int amount) {
        return new Box(minX - amount, minY - amount, minZ - amount, maxX + amount, maxY + amount, maxZ + amount);
    }

    @Override
    public String toString() {
        return minX + "," + minY + "," + minZ + " → " + maxX + "," + maxY + "," + maxZ;
    }
}
