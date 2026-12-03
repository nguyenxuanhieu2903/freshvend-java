/**
 * Utility functions for machine URL routing and identification
 */

export const extractMachineIdFromUrl = (pathname: string, search: string): string => {
  // 1. Path match: /machine/:id or /machine/:id/order
  const pathMatch = pathname.match(/\/machine\/([a-zA-Z0-9_-]+)/);
  if (
    pathMatch &&
    pathMatch[1] &&
    pathMatch[1].toLowerCase() !== 'order' &&
    pathMatch[1].toLowerCase() !== 'catalog'
  ) {
    return pathMatch[1].toUpperCase();
  }

  // 2. Query param: ?machineId=VM001 or ?m=VM001
  if (search) {
    const params = new URLSearchParams(search);
    const queryMachine = params.get('machineId') || params.get('m');
    if (queryMachine) {
      return queryMachine.toUpperCase();
    }
  }

  // Default fallback machine
  return 'VM001';
};
